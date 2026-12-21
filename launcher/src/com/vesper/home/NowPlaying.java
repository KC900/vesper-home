package com.vesper.home;

import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Build;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.List;

/**
 * The song that's playing, for the pill at the top of Home and the line in Ambient (1.9.0, asked on Reddit). Only
 * with the setting on and Android's notification access allowed; it reads the title, the artist and (when the pill
 * shows it) the cover from the music app's media controls, keeps only the song shown (in memory) and sends
 * nothing. Nothing playing (paused, stopped, none) or a video: nothing shown.
 */
final class NowPlaying {
    interface Show {
        /** {@code title} null: nothing is playing. {@code cover}: made small; null without one, or when not asked for. */
        void song(String title, String artist, Bitmap cover);
    }

    /** Settings → Song at the top, the setting's numbers (Kristof, 20 Dec): off, the words, the cover and the words, the cover alone. */
    static final int OFF = 0, WORDS = 1, COVER = 2, COVER_ONLY = 3;

    /** The stored number as one of the four; anything else (a damaged backup, say) is off. */
    static int choice(int stored) {
        return stored >= OFF && stored <= COVER_ONLY ? stored : OFF;
    }

    /** The cover is only read for the two choices that show it. */
    static boolean wantsCover(int choice) {
        return choice == COVER || choice == COVER_ONLY;
    }

    /** What the pill shows for a choice: without a cover from the music app, the words, never an empty pill. */
    static int look(int choice, boolean hasCover) {
        if (wantsCover(choice)) return hasCover ? choice : WORDS;
        return choice == WORDS ? WORDS : OFF;
    }

    static final String LISTENER = "com.vesper.home.NowPlayingListener";

    /** Android's own numbers for a session's state (PlaybackState), here so the rule can be checked off the TV. */
    static final int NONE = 0, STOPPED = 1, PAUSED = 2, PLAYING = 3, FAST_FORWARDING = 4, REWINDING = 5,
            BUFFERING = 6, ERROR = 7, CONNECTING = 8, SKIPPING_TO_PREVIOUS = 9, SKIPPING_TO_NEXT = 10,
            SKIPPING_TO_QUEUE_ITEM = 11;

    /**
     * Playing, or on its way between two songs (so skipping doesn't make the pill blink). Paused, stopped, or still
     * connecting (to a speaker, say: nothing plays yet): not.
     */
    static boolean playing(int state) {
        switch (state) {
            case PLAYING: case FAST_FORWARDING: case REWINDING: case BUFFERING:
            case SKIPPING_TO_PREVIOUS: case SKIPPING_TO_NEXT: case SKIPPING_TO_QUEUE_ITEM:
                return true;
            default:
                return false;
        }
    }

    /**
     * What a session says it plays (AudioAttributes' content type): a film or a video is no song. Music apps that
     * don't say (0) still count: most leave it unsaid, and a rule that waited for "music" would hide their songs.
     */
    static final int CONTENT_UNKNOWN = 0, CONTENT_MUSIC = 2, CONTENT_MOVIE = 3;

    /** The first non-blank of the two, trimmed; null when both are blank. */
    static String first(String a, String b) {
        if (a != null && !a.trim().isEmpty()) return a.trim();
        if (b != null && !b.trim().isEmpty()) return b.trim();
        return null;
    }

    /** What {@link #choose} asks of each session, and only as far as it needs to: most are a call to Android. */
    interface Sessions {
        String title(int i);
        String pkg(int i);
        int state(int i);
        /** What it says it plays (AudioAttributes' content type). */
        int kind(int i);
    }

    /**
     * Which session to show, in Android's own order (the most recent first): the first that has a title, isn't
     * Vesper's own, is playing and isn't a video. -1: none. Asked in that order, one session at a time, so what it
     * plays is asked only of one that could be shown (1.9.0, Codex: fewer calls on Home's main thread).
     */
    static int choose(int n, Sessions s, String own) {
        for (int i = 0; i < n; i++) {
            String title = s.title(i);
            if (title == null || title.trim().isEmpty()) continue;
            if (own != null && own.equals(s.pkg(i))) continue;
            if (!playing(s.state(i))) continue;
            if (s.kind(i) == CONTENT_MOVIE) continue;
            return i;
        }
        return -1;
    }

    /** The same, with all of it known ({@code kinds}: each one's content type). */
    static int choose(final int[] states, final String[] titles, final String[] packages, final int[] kinds, String own) {
        return choose(states.length, new Sessions() {
            @Override public String title(int i) { return titles[i]; }
            @Override public String pkg(int i) { return packages[i]; }
            @Override public int state(int i) { return states[i]; }
            @Override public int kind(int i) { return kinds[i]; }
        }, own);
    }

    /** "Song · Artist", or the song alone. */
    static String line(String title, String artist) {
        if (title == null) return "";
        return artist == null || artist.isEmpty() || artist.equals(title) ? title : title + "  \u00b7  " + artist;
    }

    /** How wide a piece of text is (px): on the TV, the line's own paint. */
    interface Width {
        float of(String s);
    }

    /**
     * Ambient's line, fitted into {@code max} (1.9.0): when it's too long, the title gives way, not the artist. The title
     * ends in … so the artist after it shows; the title keeps at least half the line, and an artist longer than the
     * rest ends in … itself (the line's own end). Seen on the Shield: "Instant Crush (feat. Julian Casablancas) · Da…".
     */
    static String fit(String title, String artist, float max, Width w) {
        String all = line(title, artist);
        if (title == null || max <= 0 || w.of(all) <= max) return all;
        String rest = all.substring(title.length());
        if (rest.isEmpty()) return all; // the title alone: the line's own …
        float room = Math.max(max / 2, max - w.of(rest));
        int lo = 0, hi = title.length() - 1; // the most of the title that fits, with its …
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (w.of(cut(title, mid)) <= room) lo = mid;
            else hi = mid - 1;
        }
        return lo == 0 ? all : cut(title, lo) + rest;
    }

    /** The first {@code n} characters and …: never part of a character as you see it, no space or open bracket before the … */
    static String cut(String s, int n) {
        while (n > 0 && inside(s, n)) n--;
        int end = n;
        while (end > 0 && " \t([{-\u2013\u2014,\u00b7".indexOf(s.charAt(end - 1)) >= 0) end--;
        return s.substring(0, end) + "\u2026";
    }

    /**
     * {@code n} falls inside one character as you see it, so a cut there would show part of it: half an emoji, emoji
     * joined into one (the singer: a person and a microphone), a skin tone or the emoji style apart from its emoji,
     * half a flag, an accent or a vowel sign apart from its letter (1.9.0, Codex's second recheck). The same rule on
     * every Android version, and checked off the TV.
     */
    static boolean inside(String s, int n) {
        if (n <= 0 || n >= s.length()) return false;
        if (Character.isLowSurrogate(s.charAt(n)) && Character.isHighSurrogate(s.charAt(n - 1))) return true;
        if (s.charAt(n - 1) == '\u200d' || s.charAt(n) == '\u200d') return true; // joined
        int cp = s.codePointAt(n);
        if (cp == 0xFE0E || cp == 0xFE0F || cp == 0x20E3) return true; // the text or emoji style, a keycap
        if (cp >= 0x1F3FB && cp <= 0x1F3FF) return true; // a skin tone
        if (cp >= 0xE0020 && cp <= 0xE007F) return true; // the tags in the flags of England, Scotland and Wales
        int type = Character.getType(cp);
        if (type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK || type == Character.COMBINING_SPACING_MARK) return true;
        if (cp >= 0x1F1E6 && cp <= 0x1F1FF) { // a flag is two of these letters: inside after an odd number of them
            int k = 0;
            for (int i = n; i > 0; ) {
                int before = s.codePointBefore(i);
                if (before < 0x1F1E6 || before > 0x1F1FF) break;
                k++;
                i -= Character.charCount(before);
            }
            return k % 2 == 1;
        }
        return false;
    }

    /**
     * How Settings switches the access on over the TV's own debugging: Android's own command for one listener. It
     * changes nothing else (no "restricted settings" rule for the whole app, which Android 13+ keeps for itself).
     */
    static String allowCommand(String pkg) {
        return "cmd notification allow_listener " + pkg + "/" + LISTENER;
    }

    /** The part of a {@code w} x {@code h} picture a square cover shows: its middle square (left, top, side). */
    static int[] square(int w, int h) {
        int side = Math.max(1, Math.min(w, h));
        return new int[] {Math.max(0, (w - side) / 2), Math.max(0, (h - side) / 2), side};
    }

    /** {@code enabled}: Android's list of listeners with notification access ("pkg/cls:pkg/cls"). */
    static boolean listed(String enabled, String pkg) {
        if (enabled == null || pkg == null) return false;
        String shortName = LISTENER.startsWith(pkg + ".") ? LISTENER.substring(pkg.length()) : null;
        for (String e : enabled.split(":")) {
            e = e.trim();
            if (e.equals(pkg + "/" + LISTENER) || (shortName != null && e.equals(pkg + "/" + shortName))) return true;
        }
        return false;
    }

    static ComponentName listener(Context c) {
        return new ComponentName(c.getPackageName(), LISTENER);
    }

    /** Notification access is on for Vesper. */
    static boolean allowed(Context c) {
        try {
            if (Build.VERSION.SDK_INT >= 27) {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) return nm.isNotificationListenerAccessGranted(listener(c));
            }
            return listed(Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners"), c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------------------ watching

    private final Context app;
    private final Show show;
    private MediaSessionManager sessions;
    private final List<Watch> watched = new ArrayList<>();
    private boolean on;
    private String shownTitle, shownArtist;
    private Bitmap shownCover;
    /** px: the cover's square in the pill; 0: no cover wanted, so none is read. */
    private int coverSize;
    /** Each change of the cover's size or choice: a small cover still being made for an earlier one is dropped. */
    private int coverGen;

    /**
     * One music app's controls, with what the pill needs of the song it last gave (Android hands it over when it
     * changes): the words, and its cover only while one is wanted and it's the song shown, until the small copy is
     * made (1.9.0, Codex: the others' big pictures aren't kept).
     */
    private final class Watch extends MediaController.Callback {
        final MediaController c;
        String title, artist;
        /** Each new set of song details: an older small cover, or one still being made for it, is for another song. */
        int rev;
        /** The music app's own picture, as it came with the song: kept only for the song shown, until its small copy is on its way. */
        Bitmap art;
        Bitmap small;
        int smallRev = -1, smallSize, makingRev = -1, makingSize;
        /** The song details read again for these ({@link #update}): once, not again for the same ones. */
        int readRev = -1;

        Watch(MediaController c) {
            this.c = c;
        }

        void take(MediaMetadata m) {
            rev++;
            title = m == null ? null : first(text(m, MediaMetadata.METADATA_KEY_TITLE), text(m, MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
            artist = m == null ? null : first(text(m, MediaMetadata.METADATA_KEY_ARTIST),
                    first(text(m, MediaMetadata.METADATA_KEY_ALBUM_ARTIST), text(m, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)));
            art = coverSize > 0 ? cover(m) : null;
        }

        @Override public void onPlaybackStateChanged(PlaybackState state) { update(); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { take(metadata); update(); }
        @Override public void onAudioInfoChanged(MediaController.PlaybackInfo info) { update(); }
        @Override public void onSessionDestroyed() { update(); }
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener listChanged = this::watch;

    NowPlaying(Context c, Show show) {
        this.app = c.getApplicationContext();
        this.show = show;
    }

    /**
     * Starts watching, if the access is allowed; otherwise shows nothing. Already watching: checks the access is still
     * there (taken back, Android stops telling: let go, so it can start again once it's back).
     */
    void start() {
        if (on && !allowed(app)) {
            stop();
            return;
        }
        if (!allowed(app)) {
            say(null, null, null);
            return;
        }
        try {
            // Already watching: asked again all the same. The access taken back and given again quickly, Android has
            // let go of the list at once and says so later, after it's back (Android 14; Codex): Home back in front
            // is where that's put right.
            if (on && sessions != null) sessions.removeOnActiveSessionsChangedListener(listChanged);
            sessions = (MediaSessionManager) app.getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName l = listener(app);
            sessions.addOnActiveSessionsChangedListener(listChanged, l, U.MAIN);
            on = true;
            watch(sessions.getActiveSessions(l));
        } catch (Throwable t) { // the access was taken back in between
            stop();
        }
    }

    void stop() {
        on = false;
        try {
            if (sessions != null) sessions.removeOnActiveSessionsChangedListener(listChanged);
        } catch (Throwable ignored) {
        }
        for (Watch w : watched) {
            try { w.c.unregisterCallback(w); } catch (Throwable ignored) {}
        }
        watched.clear(); // their covers with them
        say(null, null, null);
    }

    /**
     * px: the size of the cover's square in the pill; 0 for no cover (Song and artist), and none is read. Only the song
     * shown has its cover read again, when the pill next needs it.
     */
    void covers(int size) {
        if (size == coverSize) return;
        coverSize = size;
        coverGen++;
        for (Watch w : watched) {
            w.small = null;
            w.smallRev = w.makingRev = -1;
            w.art = null;
            w.readRev = -1; // read again: the cover was let go of, so the same song must be read anew (twice off and on)
        }
        update();
    }

    /** Android's list of sessions, now: the ones already watched keep their song and cover, new ones are read. */
    private void watch(List<MediaController> list) {
        if (!on) return;
        if ((list == null || list.isEmpty()) && !allowed(app)) { // the access was taken back: Android let go of us
            stop();
            return;
        }
        List<Watch> next = new ArrayList<>();
        if (list != null) {
            for (MediaController c : list) {
                Watch had = null;
                for (Watch w : watched) {
                    if (same(w.c, c)) { had = w; break; }
                }
                if (had != null) {
                    watched.remove(had);
                    next.add(had);
                    continue;
                }
                Watch w = new Watch(c);
                try {
                    c.registerCallback(w, U.MAIN); // first, so no change slips between the two
                } catch (Throwable gone) {
                    continue;
                }
                next.add(w); // let go of in stop() from now on, even if reading it fails
                try {
                    w.take(c.getMetadata());
                } catch (Throwable ignored) { // gone meanwhile: it says so next
                }
            }
        }
        for (Watch w : watched) {
            try { w.c.unregisterCallback(w); } catch (Throwable ignored) {}
        }
        watched.clear();
        watched.addAll(next);
        update();
    }

    private static boolean same(MediaController a, MediaController b) {
        try {
            return a.getSessionToken().equals(b.getSessionToken());
        } catch (Throwable t) {
            return false;
        }
    }

    private static int kindOf(MediaController.PlaybackInfo info) {
        try {
            return info == null || info.getAudioAttributes() == null ? CONTENT_UNKNOWN : info.getAudioAttributes().getContentType();
        } catch (Throwable t) {
            return CONTENT_UNKNOWN;
        }
    }

    /** The watched sessions as {@link #choose} asks them, each answer read from Android only when asked. */
    private final Sessions asked = new Sessions() {
        @Override public String title(int i) { return watched.get(i).title; }
        @Override public String pkg(int i) {
            try { return watched.get(i).c.getPackageName(); } catch (Throwable t) { return null; }
        }
        @Override public int state(int i) {
            try {
                PlaybackState s = watched.get(i).c.getPlaybackState();
                return s == null ? NONE : s.getState();
            } catch (Throwable t) { // a session that went away mid-read: not playing
                return NONE;
            }
        }
        // asked each time: Android says nothing when a session goes from music to a video (pretend TV, 20 Dec)
        @Override public int kind(int i) {
            try { return kindOf(watched.get(i).c.getPlaybackInfo()); } catch (Throwable t) { return CONTENT_UNKNOWN; }
        }
    };

    private void update() {
        if (!on) return;
        int i = choose(watched.size(), asked, app.getPackageName());
        Watch w = i < 0 ? null : watched.get(i);
        for (Watch x : watched) if (x != w) x.art = null; // another song's big picture isn't kept (Codex)
        if (w == null) {
            say(null, null, null);
            return;
        }
        if (coverSize <= 0) {
            say(w.title, w.artist, null);
        } else if (w.smallRev == w.rev && w.smallSize == coverSize) {
            say(w.title, w.artist, w.small);
        } else if (w.makingRev == w.rev && w.makingSize == coverSize) {
            w.art = null; // its small copy is on its way: the pill shows what it shows until then
        } else {
            if (w.art == null && w.readRev != w.rev) { // not handed over with this song, or let go of while another one was shown: read again
                MediaMetadata m;
                try { m = w.c.getMetadata(); } catch (Throwable gone) { m = null; }
                if (m != null) {
                    // the words from the same read as the cover: a music app on its next song before it says so
                    // doesn't pair that song's cover with the last one's name (1.9.0, Codex's second recheck)
                    String was = w.title, by = w.artist;
                    w.take(m);
                    w.readRev = w.rev;
                    if (!eq(was, w.title) || !eq(by, w.artist)) { // another song by now: chosen again with it
                        update();
                        return;
                    }
                }
            }
            Bitmap art = w.art;
            w.art = null; // borrowed for the small copy only
            if (art == null) { // no picture from the music app: the words
                w.small = null;
                w.smallRev = w.rev;
                w.smallSize = coverSize;
                say(w.title, w.artist, null);
            } else {
                make(w, art); // the pill shows what it shows until then, so the song and its cover come together
            }
        }
    }

    /**
     * Makes the small cover off the main thread, from the music app's picture; dropped if the song, the size or the
     * choice changed meanwhile. One that can't be made: the words.
     */
    private void make(final Watch w, final Bitmap art) {
        final int rev = w.rev, size = coverSize, gen = coverGen;
        w.makingRev = rev; // one at a time: a second call for the same song, before this one is back, waits for it
        w.makingSize = size;
        final Bitmap old = w.small;
        U.IMG.execute(() -> {
            Bitmap made = small(art, size);
            if (made != null && old != null) {
                try { if (made.sameAs(old)) made = old; } catch (Throwable ignored) {} // the same cover again: no redraw
            }
            final Bitmap done = made;
            U.MAIN.post(() -> {
                // another song, size or choice
                if (!on || !watched.contains(w) || w.rev != rev || coverSize != size || coverGen != gen) return;
                w.small = done;
                w.smallRev = rev;
                w.smallSize = size;
                update();
            });
        });
    }

    /**
     * The picture a music app gives with the song: the album's or the song's own. Only a picture it hands over: one
     * behind a web link isn't fetched (Vesper sends nothing), and the app's own icon is no cover.
     */
    private static Bitmap cover(MediaMetadata m) {
        if (m == null) return null;
        try {
            Bitmap b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
            return b;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * A square of the cover's middle, {@code size} across, of Vesper's own (never the music app's picture itself): made
     * smaller in halves first, so it stays smooth. Off the main thread. Null when Android can't copy it: the words.
     */
    private static Bitmap small(Bitmap b, int size) {
        if (b == null || size <= 0) return null;
        java.util.List<Bitmap> made = new ArrayList<>();
        try {
            if (b.isRecycled() || b.getWidth() <= 0 || b.getHeight() <= 0) return null;
            Bitmap at = b;
            if (Build.VERSION.SDK_INT >= 26 && at.getConfig() == Bitmap.Config.HARDWARE) {
                at = at.copy(Bitmap.Config.ARGB_8888, false);
                if (at == null) return null;
                made.add(at);
            }
            int[] q = square(at.getWidth(), at.getHeight());
            if (q[2] != at.getWidth() || q[2] != at.getHeight()) {
                at = Bitmap.createBitmap(at, q[0], q[1], q[2], q[2]);
                made.add(at);
            }
            while (at.getWidth() >= 4 * size) {
                at = Bitmap.createScaledBitmap(at, at.getWidth() / 2, at.getWidth() / 2, true);
                made.add(at);
            }
            Bitmap out = Bitmap.createScaledBitmap(at, size, size, true);
            if (out == b) out = b.copy(Bitmap.Config.ARGB_8888, false); // already that size: still a copy of Vesper's
            made.remove(out);
            return out;
        } catch (Throwable t) { // a picture Android can't copy: the words instead
            return null;
        } finally {
            for (Bitmap x : made) if (x != b && !x.isRecycled()) x.recycle();
        }
    }

    private static String text(MediaMetadata m, String key) {
        CharSequence t = m.getText(key);
        return t == null ? null : t.toString();
    }

    /** Tells Home only what changed, so the pill doesn't redraw on every tick of the music's progress. */
    private void say(String title, String artist, Bitmap cover) {
        if (eq(title, shownTitle) && eq(artist, shownArtist) && cover == shownCover) return;
        shownTitle = title;
        shownArtist = artist;
        shownCover = cover;
        show.song(title, artist, cover);
    }

    private static boolean eq(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }
}
