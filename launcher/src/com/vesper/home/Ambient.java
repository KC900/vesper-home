package com.vesper.home;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The rules of Ambient as the TV's own screensaver (1.7.0): what {@link AmbientDream} shows and how Settings hands
 * the TV's screensaver setting to Vesper and back. Plain Java, no Android, so the host checks run all of it.
 */
final class Ambient {
    private Ambient() {}

    // ------------------------------------------------------------------ the TV's screensaver setting

    /** Android's secure settings for the screensaver: which one (a list, the first is used) and whether one runs. */
    static final String SETTING = "screensaver_components", SETTING_ON = "screensaver_enabled";
    private static final String DREAM = "AmbientDream";

    /** Vesper's screensaver as Android writes a component: "com.vesper.home/.AmbientDream". */
    static String component(String pkg) {
        return pkg + "/." + DREAM;
    }

    /** The screensaver in use: the first of the setting's components, or null when there's none. */
    static String first(String setting) {
        if (setting == null) return null;
        String f = setting.split(",", -1)[0].trim();
        return f.isEmpty() ? null : f;
    }

    /** Whether the TV's screensaver is Vesper's (written short, or with the full class name). */
    static boolean isOurs(String setting, String pkg) {
        String f = first(setting);
        return f != null && pkg != null && (f.equals(pkg + "/." + DREAM) || f.equals(pkg + "/" + pkg + "." + DREAM));
    }

    /** Component names and nothing else: safe to hand to the TV's shell and to put back later. */
    static boolean validSetting(String s) {
        return s != null && s.length() <= 400
                && s.matches("[A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+(,[A-Za-z0-9_.$]+/[A-Za-z0-9_.$]+)*");
    }

    /**
     * What to remember before Vesper takes over, so it can be put back: the TV's own choice, or "" when there's
     * nothing to keep (it's Vesper's already, it's unset, or it isn't a plain list of components).
     */
    static String toRemember(String current, String pkg) {
        return validSetting(current) && !isOurs(current, pkg) ? current : "";
    }

    /**
     * The shell command that makes Vesper's Ambient the TV's screensaver and makes sure one runs at all (only once
     * the first part worked). Names go to the shell in single quotes: a component may hold a $ (an inner class),
     * which the shell would otherwise read as a variable, and {@link #validSetting} lets no quote in.
     */
    static String useCommand(String pkg) {
        return "settings put secure " + SETTING + " '" + component(pkg) + "' && settings put secure " + SETTING_ON + " 1";
    }

    /** Whether Android's screensaver switch, as read from the setting, is off. Unset or unreadable: not off. */
    static boolean wasOff(String enabled) {
        return enabled != null && "0".equals(enabled.trim());
    }

    /**
     * The shell command that gives the screensaver back: to what the TV had ({@code remembered}), else to the TV's
     * default (with the setting removed, Android falls back to the screensaver the TV came with). If the TV had its
     * screensaver switched off ({@code wasOff}), it's switched off again.
     */
    static String giveBackCommand(String remembered, boolean wasOff, String pkg) {
        String back = validSetting(remembered) && !isOurs(remembered, pkg)
                ? "settings put secure " + SETTING + " '" + remembered + "'"
                : "settings delete secure " + SETTING;
        return wasOff ? back + " && settings put secure " + SETTING_ON + " 0" : back;
    }

    // ------------------------------------------------------------------ what it shows

    static final int NONE = 0, PHOTOS = 1, TITLES = 2;

    /**
     * What's behind the clock. With "Art-Frame backdrop rotation" off: nothing, a clock on black. Your own
     * wallpapers when Home shows those; otherwise the spotlight's titles, which need the TMDB key; without a key,
     * wallpapers you saved are still better than black.
     */
    static int source(boolean artOn, boolean photosMode, int photos, boolean tmdbKey) {
        if (!artOn) return NONE;
        if (photosMode && photos > 0) return PHOTOS;
        if (tmdbKey) return TITLES;
        return photos > 0 ? PHOTOS : NONE;
    }

    /** The spotlight gave nothing (offline with nothing saved): wallpapers if there are any, else the clock alone. */
    static int withoutTitles(int photos) {
        return photos > 0 ? PHOTOS : NONE;
    }

    /** How wide a full-screen picture is asked for, by the TV's memory in bytes: Home's own rule (initWallWidth). */
    static int wallWidth(long totalMem) {
        return totalMem >= (2L << 30) ? 1920 : 1280;
    }

    /** TMDB's size name for a full-screen picture of that width (HomeActivity.tmdbWallSize). */
    static String tmdbSize(int wallWidth) {
        return wallWidth >= 1920 ? "original" : "w1280";
    }

    /** Minutes between pictures; long enough to look at one, short enough that nothing rests on the panel. */
    static final long ART_MS = 60_000L;
    /** A first picture that didn't come is asked for again this soon, this many times, before the minute's rhythm. */
    static final long RETRY_MS = 4_000L;
    static final int RETRIES = 3;

    /**
     * A shuffled run through a list, again and again. The same picture never comes twice in a row, also not across
     * a reshuffle (with more than one to choose from).
     */
    static final class Deck<T> {
        private final List<T> all = new ArrayList<>(), left = new ArrayList<>();
        private final Random rnd;
        private T last;

        Deck(Random rnd) {
            this.rnd = rnd;
        }

        /** Replaces what's in the deck; what was shown last is still avoided next. */
        void set(Collection<? extends T> items) {
            all.clear();
            left.clear();
            if (items != null) for (T t : items) if (t != null) all.add(t);
        }

        int size() {
            return all.size();
        }

        /** The next one, or null from an empty deck. */
        T next() {
            if (all.isEmpty()) return null;
            if (left.isEmpty()) {
                left.addAll(all);
                Collections.shuffle(left, rnd);
                if (left.size() > 1 && left.get(0).equals(last)) Collections.swap(left, 0, left.size() - 1);
            }
            last = left.remove(0);
            return last;
        }
    }

    // ------------------------------------------------------------------ where the clock sits

    /**
     * Over a picture the clock keeps its corner and moves a little each minute, like Home's Ambient: {dx, dy} in dp
     * for minute {@code step}. Six places, then round again.
     */
    static float[] nudge(int step) {
        int s = Math.floorMod(step, 6);
        return new float[] {(s % 3 - 1) * 14f, s / 3 == 0 ? 0f : -12f};
    }

    private static final float[][] ROAM = {{0f, 0f}, {1f, 1f}, {0.5f, 0f}, {0f, 1f}, {1f, 0f}, {0.5f, 1f}};

    /**
     * Alone on black the clock travels: {across, down} from 0 to 1 of the room it has, for minute {@code step}. Six
     * places, each well away from the one before, so no part of the panel carries the clock for long.
     */
    static float[] roam(int step) {
        return ROAM[Math.floorMod(step, ROAM.length)].clone();
    }

    // ------------------------------------------------------------------ the evening look (1.9.0)

    /** How long the screensaver's pictures take to turn to the evening look and back: Home's own fade. */
    static final int TONE_FADE_MS = 4000;

    /**
     * How the screensaver's pictures follow the evening look: -1 when they're there already (nothing again each
     * minute), 0 for at once (its first picture, or Reduced motion), else a fade of that many ms.
     */
    static int toneFade(float now, float target, boolean reducedMotion, boolean first) {
        if (Math.abs(now - target) < 0.01f) return -1;
        return reducedMotion || first ? 0 : TONE_FADE_MS;
    }

    // ------------------------------------------------------------------ OK opens the title on screen (1.7.1)

    /** OK, at its first press: the one button that opens the title on screen. Every other one only ends Ambient. */
    static boolean opens(int action, int keyCode, int repeat) {
        return action == android.view.KeyEvent.ACTION_DOWN && repeat == 0
                && (keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER || keyCode == android.view.KeyEvent.KEYCODE_ENTER
                || keyCode == android.view.KeyEvent.KEYCODE_NUMPAD_ENTER);
    }

    /**
     * The remote's music buttons (1.9.0): in Home's Ambient they go on to the music app, press and release, and Ambient
     * stays, as on Home itself, where nothing of Vesper's reads them. The TV's own screensaver still ends on any button.
     */
    static boolean music(int keyCode) {
        switch (keyCode) {
            case android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case android.view.KeyEvent.KEYCODE_MEDIA_PLAY:
            case android.view.KeyEvent.KEYCODE_MEDIA_PAUSE:
            case android.view.KeyEvent.KEYCODE_MEDIA_NEXT:
            case android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
            case android.view.KeyEvent.KEYCODE_MEDIA_REWIND:
            case android.view.KeyEvent.KEYCODE_MEDIA_STOP:
                return true;
            default:
                return false;
        }
    }

    /** What a button does in Home's Ambient: goes on to Android, opens the title on screen, brings Home back, or nothing. */
    static final int GOES_ON = 0, OPENS = 1, WAKES = 2, EATEN = 3;

    /**
     * What a button does in Home's Ambient. The music buttons go on, pressed, held and let go. Volume and mute go on
     * when pressed. OK opens the title on screen; any other press brings Home back. The rest (a release, a repeat
     * after the first press) does nothing here.
     */
    static int press(int action, int keyCode, int repeat) {
        if (music(keyCode)) return GOES_ON;
        if (action != android.view.KeyEvent.ACTION_DOWN) return EATEN;
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
                || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_MUTE) return GOES_ON;
        return opens(action, keyCode, repeat) ? OPENS : WAKES;
    }

    /** How far apart Home leaving the front and the screensaver starting may be and still be the same moment. */
    static final long LEFT_MS = 5_000;

    /**
     * Whether the screensaver started over Vesper's Home. Android may keep Home in front behind it or pause it as it
     * starts. Over any other app, OK only wakes the TV, as with any screensaver.
     */
    static boolean overHome(boolean homeInFront, long homeLeftAt, long startedAt) {
        return homeInFront || (homeLeftAt > 0 && Math.abs(startedAt - homeLeftAt) <= LEFT_MS);
    }

    /** What OK asked for in the screensaver, kept for the moment Home needs to be back in front. Given out once. */
    static final class Pick<T> {
        static final long KEEP_MS = 8_000;
        private T item;
        private long at;

        void offer(T item, long now) {
            this.item = item;
            at = now;
        }

        T take(long now) {
            T t = now - at <= KEEP_MS ? item : null;
            item = null;
            return t;
        }
    }
}
