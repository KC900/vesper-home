package com.vesper.home;

import android.content.Context;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ambient's pictures of a film (1.9.0): its normal picture first; when the film comes around again, one clean
 * alternate from TMDB if it has one ({@link Streaming#tmdbAlternate}), else the normal picture again. At most
 * {@link #PER_FILM} pictures a film. Home's Ambient and the TV's screensaver each keep one. The Spotlight keeps its one
 * picture. Main thread, except the lookup, which runs one at a time.
 */
final class FilmPictures {
    /** Pictures a film can have in Ambient: its normal one and one alternate. */
    static final int PER_FILM = 2;
    /** An alternate not on the TV by then is late: the normal picture comes instead. */
    static final long ALT_WAIT_MS = 12_000L;
    /** What a clean alternate must be: this wide or more, and this widescreen or more (width over height). */
    static final int MIN_W = 1280;
    static final double MIN_ASPECT = 1.65;

    /** How many times each film was really on the wall here: not its turn in the shuffle, not a picture that failed. */
    private final Map<String, Integer> shown = new LinkedHashMap<String, Integer>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Integer> e) { return size() > 256; }
    };
    /** A lookup is on its way: the next film takes its normal picture (one at a time, never a burst). */
    private boolean looking;
    /** The normal picture that comes if the alternate is late; taken away when it isn't needed. */
    private Runnable plainLater;
    /** Which turn is the newest: an older one's answers are dropped. */
    private int gen;
    /** Where the last turn's picture goes: a new turn, or {@link #stop}, takes it back at once (Img.forget). */
    private Object lastTarget;
    /**
     * The alternate each film got, with the normal picture it was chosen beside: the same one next time while that
     * picture stays (TMDB's answer, asked again after six hours, could rank another first).
     */
    private final Map<String, String[]> alternates = new LinkedHashMap<String, String[]>(32, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String[]> e) { return size() > 256; }
    };

    /** One of TMDB's backdrops of a title, as its /images answer lists it. */
    static final class Backdrop {
        final String file, lang;
        final int width, votes;
        final double aspect, rating;

        Backdrop(String file, String lang, int width, double aspect, int votes, double rating) {
            this.file = file;
            this.lang = lang;
            this.width = width;
            this.aspect = aspect;
            this.votes = votes;
            this.rating = rating;
        }
    }

    /** Whether a film shown this many times takes its alternate now: never the first time, then every other time. */
    static boolean alternateTurn(int timesShown) {
        return PER_FILM > 1 && timesShown > 0 && timesShown % PER_FILM != 0;
    }

    /**
     * The file of a TMDB picture's address ("/abc.jpg"), whatever size it asks for; null for another address. Plain
     * Java, for the host checks.
     */
    static String tmdbFile(String url) {
        if (url == null) return null;
        String at = "image.tmdb.org/t/p/";
        int i = url.indexOf(at);
        if (i < 0) return null;
        int slash = url.indexOf('/', i + at.length());
        if (slash < 0) return null;
        int end = url.length();
        int q = url.indexOf('?', slash), h = url.indexOf('#', slash);
        if (q >= 0) end = Math.min(end, q);
        if (h >= 0) end = Math.min(end, h);
        return end - slash > 1 ? url.substring(slash, end) : null;
    }

    /**
     * The alternate's file among a title's backdrops: no language tag, {@link #MIN_W} wide or more, {@link #MIN_ASPECT}
     * or wider, and not the file of the {@code first} picture; the one with the most votes, then the best rating. Null
     * when none fits, or when the first picture isn't TMDB's (its file can't be told apart). Plain Java.
     */
    static String choose(List<Backdrop> all, String first) {
        String firstFile = tmdbFile(first);
        if (all == null || firstFile == null) return null;
        Backdrop best = null;
        for (Backdrop b : all) {
            if (b == null || b.file == null || !b.file.startsWith("/") || b.file.length() < 2 || b.file.equals(firstFile)) continue;
            if (b.lang != null && !b.lang.isEmpty()) continue;
            if (b.width < MIN_W || b.aspect < MIN_ASPECT) continue;
            if (best == null || b.votes > best.votes || (b.votes == best.votes && b.rating > best.rating)) best = b;
        }
        return best == null ? null : best.file;
    }

    /** A film was on the wall, really: the next time it comes, it may take its other picture. */
    void shown(Nuvio.Item it) {
        if (it == null) return;
        String k = HomeActivity.trendKey(it);
        Integer n = shown.get(k);
        shown.put(k, n == null ? 1 : n + 1);
    }

    int times(Nuvio.Item it) {
        Integer n = it == null ? null : shown.get(HomeActivity.trendKey(it));
        return n == null ? 0 : n;
    }

    /**
     * Loads the film's picture for this turn into {@code cb}: its normal one ({@code picture}, asked for at {@code size}),
     * or, when it's the alternate's turn, the alternate at the same size. Missing, offline or late: the normal one.
     * The same {@code owner} and {@code target} for both, so only the newest is answered; a newer turn, or
     * {@link #stop}, drops what this one still had on its way.
     */
    void load(final Context app, final Nuvio.Item it, String picture, final String size, final int reqW,
              final Object owner, final Object target, final Img.Cb cb) {
        final String normal = Img.sized(picture, size);
        stop();
        lastTarget = target;
        final int g = gen;
        // every answer of this turn, the normal picture's too, only while it's still the newest turn
        final Img.Cb mine = bm -> { if (g == gen) cb.done(bm); };
        if (looking || it == null || it.tmdbPath() == null || !alternateTurn(times(it)) || android.text.TextUtils.isEmpty(Streaming.tmdbKey(app))) {
            Img.load(app, normal, reqW, Img.Lane.HERO, owner, target, mine);
            return;
        }
        final String film = HomeActivity.trendKey(it);
        final boolean[] settled = {false};
        final Runnable plain = () -> {
            if (settled[0] || g != gen) return;
            settled[0] = true;
            dropPlain();
            Img.load(app, normal, reqW, Img.Lane.HERO, owner, target, mine);
        };
        plainLater = plain;
        U.MAIN.postDelayed(plain, ALT_WAIT_MS);
        String[] had = alternates.get(film);
        if (had != null && had[0].equals(normal)) { // chosen before, beside this same picture: that one again
            alternate(app, had[1], size, reqW, owner, target, g, settled, plain, mine);
            return;
        }
        looking = true;
        U.IO.execute(() -> {
            String alt = null;
            try {
                alt = Streaming.tmdbAlternate(app, it, normal);
            } catch (Throwable ignored) {
            }
            final String found = alt;
            U.MAIN.post(() -> {
                looking = false;
                if (settled[0] || g != gen) return;
                if (found == null) { plain.run(); return; }
                alternates.put(film, new String[] {normal, found});
                alternate(app, found, size, reqW, owner, target, g, settled, plain, mine);
            });
        });
    }

    /** The alternate at the turn's size into {@code cb}; missing or late: {@code plain}, the normal picture. */
    private void alternate(Context app, String alt, String size, int reqW, Object owner, Object target, final int g,
                           final boolean[] settled, final Runnable plain, final Img.Cb cb) {
        Img.load(app, Img.sized(alt, size), reqW, Img.Lane.HERO, owner, target, bm -> {
            if (settled[0] || g != gen) return;
            if (bm == null) { plain.run(); return; }
            settled[0] = true;
            dropPlain();
            cb.done(bm);
        });
    }

    /**
     * Ambient ended, or another turn began: what the last turn still had on its way is dropped, its picture's place
     * taken back at once (a new turn still looking up its alternate hasn't asked for a picture yet).
     */
    void stop() {
        gen++;
        dropPlain();
        if (lastTarget != null) Img.forget(lastTarget);
        lastTarget = null;
    }

    private void dropPlain() {
        if (plainLater != null) U.MAIN.removeCallbacks(plainLater);
        plainLater = null;
    }
}
