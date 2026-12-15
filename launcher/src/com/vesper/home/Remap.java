package com.vesper.home;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Remote buttons with a job of their own (1.7.0): a spare button on the remote opens an app, All apps, Live TV,
 * Vesper's settings or Home, or does nothing. The Home-button service sees the press first and acts on it; Settings
 * edits the list. Plain Java, no Android, so the host checks run all of it.
 *
 * The buttons the TV can't be used without (Home, Back, the arrows, OK, volume, power) can never get a job here: a
 * mistake with one of those would lock you out of the TV.
 */
final class Remap {
    private Remap() {}

    /** Where the list is kept: "keyCode=action;keyCode=action". For this TV, all profiles; it travels in a backup. */
    static final String P_MAP = "remap_v1";
    /** More than this isn't a remote any more. */
    static final int MAX = 12;

    static final String APP = "app:", ALL_APPS = "apps", GUIDE = "guide", SETTINGS = "settings", HOME = "home", NOTHING = "none";

    /** What the service looks at on every key press: never changed in place, swapped whole. */
    static volatile Map<Integer, String> current = Collections.emptyMap();

    // Android's key codes (android.view.KeyEvent), written out because there's no Android here
    private static final int UNKNOWN = 0, HOME_KEY = 3, BACK = 4, DPAD_UP = 19, DPAD_CENTER = 23, VOLUME_UP = 24,
            VOLUME_DOWN = 25, POWER = 26, ENTER = 66, MUTE = 91, BUTTON_A = 96, BUTTON_B = 97, BUTTON_MODE = 110,
            ESCAPE = 111, NUMPAD_ENTER = 160, VOLUME_MUTE = 164, TV_POWER = 177, BUTTON_12 = 199, SLEEP = 223,
            WAKEUP = 224, DPAD_UP_LEFT = 268, DPAD_DOWN_RIGHT = 271, SOFT_SLEEP = 276;

    /**
     * Whether a button may get a job. Never the ones the TV needs: Home, Back (and Escape), the arrows and OK (also
     * a game controller's A, B and its Home-like Mode button), volume and both mutes (some remotes send the
     * microphone's for Mute), power, sleep (both kinds) and wake. The Shield's Netflix button can have one too
     * (1.7.0): NVIDIA may open Netflix first, and then the job follows ({@link #afterNetflixButton}).
     */
    static boolean allowed(int keyCode, boolean shield) {
        if (keyCode <= UNKNOWN) return false;
        if (keyCode == HOME_KEY || keyCode == BACK || keyCode == ESCAPE) return false;
        if (keyCode >= DPAD_UP && keyCode <= DPAD_CENTER) return false;
        if (keyCode >= DPAD_UP_LEFT && keyCode <= DPAD_DOWN_RIGHT) return false;
        if (keyCode == ENTER || keyCode == NUMPAD_ENTER || keyCode == BUTTON_A || keyCode == BUTTON_B || keyCode == BUTTON_MODE) return false;
        if (keyCode == VOLUME_UP || keyCode == VOLUME_DOWN || keyCode == VOLUME_MUTE || keyCode == MUTE) return false;
        if (keyCode == POWER || keyCode == TV_POWER || keyCode == SLEEP || keyCode == SOFT_SLEEP || keyCode == WAKEUP) return false;
        return true;
    }

    static final String NETFLIX_APP = "com.netflix.ninja", PLAY_STORE = "com.android.vending";
    /** After the Shield's Netflix button: nothing, the button's job (Nothing: back where you were), or back (no job). */
    static final int AFTER_NONE = 0, AFTER_JOB = 1, AFTER_BACK = 2;

    /**
     * NVIDIA's system answers the Shield's Netflix button itself: it opens Netflix, or Netflix's Play Store page when
     * the app is switched off. What to do when {@code pkg} comes to the front {@code sinceMs} after a press: with a
     * job, that job once per press (the app stays on and usable from Home); without one, only the old answer to
     * the Play Store page (Disable Netflix button), back where you were, at most three times. Only within 4 s.
     */
    static int afterNetflixButton(String pkg, long sinceMs, String job, boolean jobDone, int bounces, boolean quiet) {
        if (pkg == null || sinceMs < 0 || sinceMs >= 4000) return AFTER_NONE;
        boolean netflix = NETFLIX_APP.equals(pkg), store = PLAY_STORE.equals(pkg);
        if (!netflix && !store) return AFTER_NONE;
        if (job != null) return jobDone ? AFTER_NONE : AFTER_JOB;
        return store && quiet && bounces < 3 ? AFTER_BACK : AFTER_NONE;
    }

    /**
     * The job a Netflix button press answers if NVIDIA brings Netflix up anyway: Settings asking which button undoes
     * it, a TV that's awake runs the button's job over it, and a sleeping TV (the press only wakes it) gets nothing of
     * ours, so the button does what it always did (Gemini's final 1.7.0 review, P2-2).
     */
    static String netflixJobAtPress(boolean asking, boolean awake, String job) {
        if (asking) return NOTHING;
        return awake ? job : null;
    }

    /** A button's name for people: the Shield's button 12 is its Netflix button. */
    static String buttonName(int keyCode, String androidName, boolean shield) {
        return shield && keyCode == BUTTON_12 ? Tr.s(R.string.remote_netflix_name) : keyLabel(keyCode, androidName);
    }

    /** One of the fixed jobs, or "app:" with a plain package name. */
    static boolean validAction(String action) {
        if (action == null) return false;
        if (action.equals(ALL_APPS) || action.equals(GUIDE) || action.equals(SETTINGS) || action.equals(HOME) || action.equals(NOTHING)) return true;
        if (!action.startsWith(APP)) return false;
        String pkg = action.substring(APP.length());
        return pkg.length() <= 200 && pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+");
    }

    /**
     * The saved list, read with suspicion (it can come from a backup someone edited): only buttons that may get a
     * job, only real jobs, each button once (the first wins), at most {@link #MAX}. In the order it was saved.
     */
    static Map<Integer, String> parse(String text, boolean shield) {
        Map<Integer, String> out = new LinkedHashMap<>();
        if (text == null || text.length() > 8000) return out;
        for (String part : text.split(";")) {
            if (out.size() >= MAX) break;
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            int code;
            try {
                code = Integer.parseInt(part.substring(0, eq).trim());
            } catch (NumberFormatException e) {
                continue;
            }
            String action = part.substring(eq + 1).trim();
            if (allowed(code, shield) && validAction(action) && !out.containsKey(code)) out.put(code, action);
        }
        return out;
    }

    static String format(Map<Integer, String> map) {
        StringBuilder b = new StringBuilder();
        if (map != null) {
            for (Map.Entry<Integer, String> e : map.entrySet()) {
                if (b.length() > 0) b.append(';');
                b.append(e.getKey()).append('=').append(e.getValue());
            }
        }
        return b.toString();
    }

    /**
     * {@code map} with this button's job set (a button that had one keeps its place in the list), or null when it
     * can't be: a button the TV needs, no real job, or the list is full.
     */
    static Map<Integer, String> with(Map<Integer, String> map, int keyCode, String action, boolean shield) {
        if (!allowed(keyCode, shield) || !validAction(action)) return null;
        Map<Integer, String> out = new LinkedHashMap<>(map);
        if (!out.containsKey(keyCode) && out.size() >= MAX) return null;
        out.put(keyCode, action);
        return out;
    }

    static Map<Integer, String> without(Map<Integer, String> map, int keyCode) {
        Map<Integer, String> out = new LinkedHashMap<>(map);
        out.remove(keyCode);
        return out;
    }

    /**
     * Settings' "Press the button" question, one at a time. The service hands the press over through the main
     * thread's queue, so an answer can arrive after the question ended (Settings was covered, Cancel, the timeout):
     * each question has its own number, and only an answer to the open one counts. Main thread only.
     */
    static final class Asking {
        private int open, last;

        /** A new question; an answer to any older one no longer counts. */
        int open() {
            last = last == Integer.MAX_VALUE ? 1 : last + 1;
            open = last;
            return open;
        }

        /** Ends the open question, if there is one. True when one was open. */
        boolean close() {
            boolean was = open != 0;
            open = 0;
            return was;
        }

        boolean isOpen() {
            return open != 0;
        }

        /** An answer to question {@code n}: taken once, and only while that question is the open one. */
        boolean answer(int n) {
            if (n == 0 || n != open) return false;
            open = 0;
            return true;
        }
    }

    static final int PASS = 0, FIRE = 1, SWALLOW = 2, ANSWER = 3;

    /**
     * What the service does with a key event. A button without a job passes untouched, so the app in front gets it
     * as always (and held buttons keep repeating there). A button with a job fires once, when it goes down; the
     * repeats while it's held and its release are swallowed, so the app in front never sees half a press.
     */
    static int decide(Map<Integer, String> map, int keyCode, boolean down, int repeat) {
        if (map == null || map.isEmpty() || !map.containsKey(keyCode)) return PASS;
        return down && repeat == 0 ? FIRE : SWALLOW;
    }

    /**
     * What the service does with each key event, press after press: {@link #decide} plus what it has to remember
     * between events. A press taken for Settings' question is swallowed until it's released, and a fresh press of
     * the same button means its release got lost, so that one counts again. While the TV is asleep nothing fires:
     * Android gets the press (it may wake the TV), and that button's repeats and release go along with it.
     * Asleep is asked only for a button with a job, so the other buttons cost nothing. One per service.
     */
    static final class Gate {
        private int taken = -1, passed = -1;

        /** PASS, FIRE, SWALLOW, or ANSWER (the press answers Settings' question: no app sees it). */
        int key(Map<Integer, String> map, int keyCode, boolean down, int repeat, boolean asking, java.util.function.BooleanSupplier awake) {
            if (keyCode == taken) {
                if (!down) {
                    taken = -1;
                    return SWALLOW;
                }
                if (repeat > 0) return SWALLOW;
                taken = -1; // pressed again: its release never came
            }
            if (keyCode == passed) {
                if (!down) {
                    passed = -1;
                    return PASS;
                }
                if (repeat > 0) return PASS;
                passed = -1;
            }
            if (asking && down && repeat == 0) {
                taken = keyCode;
                return ANSWER;
            }
            int verdict = decide(map, keyCode, down, repeat);
            if (verdict == PASS) return PASS;
            if (!awake.getAsBoolean()) {
                if (down) passed = keyCode;
                return PASS;
            }
            return verdict;
        }
    }

    /**
     * A button's name for the list, from Android's name for its key code ("KEYCODE_MEDIA_PLAY_PAUSE" becomes
     * "Media play pause"); a code Android has no name for is "Button 305". Android's names stay English: there are
     * hundreds, and they're what a search for the button finds.
     */
    static String keyLabel(int keyCode, String androidName) {
        String n = androidName == null ? "" : androidName.trim();
        if (n.startsWith("KEYCODE_")) n = n.substring("KEYCODE_".length());
        if (n.isEmpty() || n.matches("\\d+")) return Tr.s(R.string.remote_button_number, keyCode);
        n = n.replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    /** A job in words; {@code appName} is the app's name for an "app:" job (null: it isn't installed). */
    static String actionLabel(String action, String appName) {
        if (action == null) return Tr.s(R.string.remote_job_nothing);
        if (action.startsWith(APP)) {
            return appName == null || appName.isEmpty() ? Tr.s(R.string.remote_job_missing_app) : Tr.s(R.string.remote_job_open_app, appName);
        }
        switch (action) {
            case ALL_APPS: return Tr.s(R.string.remote_job_all_apps);
            case GUIDE: return Tr.s(R.string.remote_job_live_tv);
            case SETTINGS: return Tr.s(R.string.remote_job_settings);
            case HOME: return "Vesper Home"; // a name
            default: return Tr.s(R.string.remote_job_nothing);
        }
    }

    /** The package of an "app:" job, else null. */
    static String appOf(String action) {
        return action != null && action.startsWith(APP) && validAction(action) ? action.substring(APP.length()) : null;
    }
}
