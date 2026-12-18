package com.vesper.home;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.SystemClock;
import android.service.dreams.DreamService;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Ambient as the TV's own screensaver (1.7.0): Android starts it when the TV has been idle, whatever app was in
 * front, also on a TV where Vesper isn't the home screen. It shows what Home's Ambient shows: your own wallpapers
 * when Home uses those, otherwise the spotlight's titles (from what Home already saved, with the TMDB key you
 * have), a new one every minute, with the clock and the title's name. With "Art-Frame backdrop rotation" off it's
 * a clock that travels over black. Any button ends it, as with the TV's own; when it started over Vesper's Home, OK
 * also opens the title on screen there (1.7.1).
 *
 * It follows the two Ambient switches in Home & ambient. Which screensaver the TV uses is Android's setting:
 * Settings, Home & ambient, TV screensaver hands it to Vesper and back.
 *
 * Nothing here may stop Vesper: this runs in Home's process, so every entry point is guarded, and what goes wrong
 * ends the screensaver (or leaves a black screen) instead.
 */
public class AmbientDream extends DreamService {
    private static final String TAG = "VesperAmbient";
    private static final int FADE_MS = 2500;

    private final Object owner = new Object(), slot = new Object();
    private final Ambient.Deck<String> photos = new Ambient.Deck<>(new java.util.Random());
    private final Ambient.Deck<Nuvio.Item> titles = new Ambient.Deck<>(new java.util.Random());
    private SharedPreferences prefs;
    private FrameLayout root, art;
    private HeroWall wall;
    private LinearLayout clockBox;
    private TextView clock, date, credit;
    private boolean dreaming, timeRxOn, clock24, artShown;
    private int source = Ambient.NONE, token, step, retries, wallW = 1920, edge = 64;
    /** The title on screen; null for your own wallpapers, the clock alone, or before the first picture. */
    private Nuvio.Item shown;
    private long startedAt;
    /** The title OK asked for, for Home to open once it's back in front. */
    static final Ambient.Pick<Nuvio.Item> PICK = new Ambient.Pick<>();

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        try {
            setInteractive(false); // any button ends it
            setFullscreen(true);
            setScreenBright(true);
            build();
        } catch (Throwable t) {
            Log.w(TAG, "couldn't build it: black instead", t);
            root = null;
            wall = null;
            clockBox = null;
            credit = null;
            try {
                View black = new View(this);
                black.setBackgroundColor(Color.BLACK);
                setContentView(black);
            } catch (Throwable ignored) {}
        }
    }

    private void build() {
        U.initScreen(this);
        V.init(this);
        prefs = U.prefs(this);
        wallW = Ambient.wallWidth(totalMem());
        HomeActivity.WALL_W = wallW; // Home's own rule, for when Home hasn't run in this process: Img.fitTo reads it
        Img.fitTo(U.lowRam(this), U.midRam(this));
        clock24 = prefs.getBoolean(U.P_CLOCK_24H, true);
        edge = V.edge(this);

        FrameLayout r = new FrameLayout(this);
        r.setBackgroundColor(Color.BLACK);
        if (prefs.getBoolean(U.P_AMBIENT_ART, true)) {
            // The picture and its shade wait unseen until a first picture is there: until then it's black, not a gradient.
            art = new FrameLayout(this);
            art.setAlpha(0f);
            wall = new HeroWall(this);
            wall.setDriftMs(24000);
            wall.setDriftOff(prefs.getBoolean(U.P_REDUCED_MOTION, false));
            art.addView(wall, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
            View shade = new View(this);
            shade.setBackgroundColor(0x52000000); // Home's Ambient: 32% black, so the clock reads on any picture
            art.addView(shade, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));
            r.addView(art, U.flp(U.MATCH, U.MATCH, Gravity.CENTER));

            credit = V.caps(this, "", 9.5f, U.alpha(V.TEXT, 0.72f));
            credit.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
            credit.setAlpha(0f);
            FrameLayout.LayoutParams clp = U.flp(U.WRAP, U.WRAP, Gravity.BOTTOM | Gravity.START);
            clp.leftMargin = V.px(edge);
            clp.bottomMargin = V.dp(40);
            r.addView(credit, clp);
        }
        if (prefs.getBoolean(U.P_AMBIENT_CLOCK, true)) {
            clockBox = U.col(this);
            clockBox.setGravity(Gravity.END);
            clock = V.text(this, "", 38, 300, V.TEXT);
            clock.setLetterSpacing(0.01f);
            clock.setShadowLayer(V.dpf(14), 0, V.dpf(2), 0xB3000000);
            clockBox.addView(clock);
            date = V.text(this, "", 11, 500, U.alpha(V.TEXT, 0.65f));
            date.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            dlp.topMargin = V.dp(4);
            clockBox.addView(date, dlp);
            clockBox.setAlpha(0.80f);
            r.addView(clockBox, U.flp(U.WRAP, U.WRAP, Gravity.TOP | Gravity.START));
            // The time got wider or narrower, or the first layout: keep it in its place, without a glide
            clockBox.addOnLayoutChangeListener((v, l, t, rt, b, ol, ot, or, ob) -> {
                if (rt - l != or - ol || b - t != ob - ot) guarded(() -> placeClock(false));
            });
        }
        setContentView(r);
        root = r;
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        guarded(this::start);
    }

    /** Any button ends the screensaver (Android does that); OK over Vesper's Home leaves word which title to open. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        guarded(() -> {
            if (dreaming && shown != null && Ambient.opens(e.getAction(), e.getKeyCode(), e.getRepeatCount())
                    && Ambient.overHome(HomeActivity.inFront, HomeActivity.leftFrontAt, startedAt)) {
                PICK.offer(shown, SystemClock.uptimeMillis());
            }
        });
        return super.dispatchKeyEvent(e);
    }

    private void start() {
        if (root == null) return;
        dreaming = true;
        shown = null;
        startedAt = SystemClock.uptimeMillis();
        final int t = ++token;
        step = 0;
        retries = 0;
        updateClock();
        if (!timeRxOn) {
            IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
            f.addAction(Intent.ACTION_TIME_CHANGED);
            f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            registerReceiver(timeRx, f);
            timeRxOn = true;
        }
        U.MAIN.removeCallbacks(minute);
        U.MAIN.postDelayed(minute, Ambient.ART_MS);
        if (wall == null) return; // the clock alone
        wall.resume();
        final Context app = getApplicationContext();
        final boolean photosMode = Wallpapers.MODE_PHOTOS.equals(prefs.getString(Wallpapers.P_MODE, Wallpapers.MODE_TITLES));
        // a list of your own (Settings › Titles from) needs no TMDB key
        final boolean key = !TextUtils.isEmpty(Streaming.tmdbKey(app)) || SpotSource.own(app);
        U.IO.execute(() -> {
            List<String> ids = new ArrayList<>();
            final List<Nuvio.Item> list = new ArrayList<>();
            int src = Ambient.NONE;
            try {
                ids = Wallpapers.ids(app);
                src = Ambient.source(true, photosMode, ids.size(), key);
                if (src == Ambient.TITLES) {
                    // The same titles as Home's spotlight; mostly from what Home saved, the network only when that's old
                    for (Nuvio.Item it : SpotSource.forScreensaver(app)) if (SpotSource.picture(it) != null) list.add(it);
                    if (list.isEmpty()) src = Ambient.withoutTitles(ids.size());
                }
            } catch (Throwable e) {
                Log.w(TAG, "no pictures", e);
                src = Ambient.NONE;
            }
            final int found = src;
            final List<String> foundIds = ids;
            U.MAIN.post(() -> guarded(() -> {
                if (!dreaming || t != token) return;
                source = found;
                photos.set(foundIds);
                titles.set(list);
                nextArt();
            }));
        });
    }

    /** Every minute: the clock moves on and the next picture comes. */
    private final Runnable minute = new Runnable() {
        @Override public void run() {
            guarded(() -> {
                if (!dreaming) return;
                step++;
                placeClock(true);
                nextArt();
                U.MAIN.postDelayed(this, Ambient.ART_MS);
            });
        }
    };

    private final Runnable retry = () -> guarded(this::nextArt);

    private void nextArt() {
        if (!dreaming || wall == null || source == Ambient.NONE) return;
        final Nuvio.Item item = source == Ambient.TITLES ? titles.next() : null;
        final String id = source == Ambient.PHOTOS ? photos.next() : null;
        final String uri = item != null ? Img.sized(SpotSource.picture(item), Ambient.tmdbSize(wallW))
                : id != null ? Wallpapers.uri(this, id) : null;
        if (uri == null) return;
        final int t = token;
        Img.load(getApplicationContext(), uri, wallW, Img.Lane.HERO, owner, slot, bm -> guarded(() -> {
            if (!dreaming || t != token || wall == null) return;
            if (bm == null) {
                // No first picture yet: try another soon, a few times, instead of a minute of black
                if (!artShown && retries++ < Ambient.RETRIES) {
                    U.MAIN.removeCallbacks(retry);
                    U.MAIN.postDelayed(retry, Ambient.RETRY_MS);
                }
                return;
            }
            showArt(bm, item);
        }));
    }

    private void showArt(Bitmap bm, Nuvio.Item item) {
        shown = item;
        if (!artShown) {
            artShown = true;
            wall.show(bm, 1); // in place at once; the whole picture layer fades in from black
            art.animate().alpha(1f).setDuration(FADE_MS).start();
            placeClock(true); // from travelling over black to its corner
        } else {
            wall.show(bm, FADE_MS);
        }
        if (credit == null) return;
        String name = item == null || TextUtils.isEmpty(item.title) ? ""
                : TextUtils.isEmpty(item.year) ? item.title : item.title + "  ·  " + item.year;
        credit.setText(name);
        credit.animate().cancel();
        credit.animate().alpha(name.isEmpty() ? 0f : 0.72f).setDuration(600).start();
    }

    /** Over a picture: its corner, nudged each minute. Alone on black: one of six places across the screen. */
    private void placeClock(boolean animate) {
        if (clockBox == null || root == null || clockBox.getWidth() == 0) return;
        int w = root.getWidth() > 0 ? root.getWidth() : U.W, h = root.getHeight() > 0 ? root.getHeight() : U.H;
        float padX = V.px(edge), padY = V.dp(38);
        float roomX = Math.max(0f, w - 2 * padX - clockBox.getWidth()), roomY = Math.max(0f, h - 2 * padY - clockBox.getHeight());
        final boolean alone = !artShown;
        final float x, y;
        if (alone) {
            float[] at = Ambient.roam(step);
            x = padX + at[0] * roomX;
            y = padY + at[1] * roomY;
        } else {
            float[] n = Ambient.nudge(step);
            x = padX + roomX + V.dpf(n[0]);
            y = padY + roomY + V.dpf(n[1]);
        }
        clockBox.animate().cancel();
        if (!animate) {
            clockBox.setTranslationX(x);
            clockBox.setTranslationY(y);
            clockBox.setAlpha(0.80f);
        } else if (alone || Math.abs(clockBox.getTranslationX() - x) > V.dp(40) || Math.abs(clockBox.getTranslationY() - y) > V.dp(40)) {
            // far away: out, over, in
            clockBox.animate().alpha(0f).setDuration(700).withEndAction(() -> {
                if (!dreaming) return;
                clockBox.setTranslationX(x);
                clockBox.setTranslationY(y);
                clockBox.animate().alpha(0.80f).setDuration(700).start();
            }).start();
        } else {
            clockBox.animate().alpha(0.80f).translationX(x).translationY(y).setDuration(1800).start();
        }
    }

    private void updateClock() {
        if (clock == null) return;
        Date now = new Date();
        clock.setText(clock24 ? DateFormat.format("HH:mm", now).toString() : DateFormat.getTimeFormat(this).format(now));
        date.setText(DateFormat.format(Tr.datePattern(java.util.Locale.getDefault(), "EEEE, d MMMM", "EEEEdMMMM"), now));
    }

    private final BroadcastReceiver timeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            guarded(AmbientDream.this::updateClock);
        }
    };

    @Override public void onDreamingStopped() {
        guarded(this::stop);
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        guarded(() -> {
            stop();
            if (wall != null) wall.release();
        });
        super.onDetachedFromWindow();
    }

    private void stop() {
        dreaming = false;
        token++;
        U.MAIN.removeCallbacks(minute);
        U.MAIN.removeCallbacks(retry);
        if (timeRxOn) {
            timeRxOn = false;
            try {
                unregisterReceiver(timeRx);
            } catch (Throwable ignored) {}
        }
        Img.cancel(owner);
        if (clockBox != null) clockBox.animate().cancel();
        if (art != null) art.animate().cancel();
        if (credit != null) credit.animate().cancel();
        if (wall != null) wall.pause();
    }

    /** Runs {@code r}; whatever it throws ends the screensaver instead of Vesper. */
    private void guarded(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            Log.w(TAG, "ending the screensaver", t);
            try {
                dreaming = false;
                token++;
                U.MAIN.removeCallbacks(minute);
                U.MAIN.removeCallbacks(retry);
                finish();
            } catch (Throwable ignored) {}
        }
    }

    private long totalMem() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            return mi.totalMem;
        } catch (Throwable t) {
            return 0; // unknown: the smaller pictures
        }
    }
}
