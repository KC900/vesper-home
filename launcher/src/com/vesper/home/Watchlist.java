package com.vesper.home;

import android.content.Context;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Lightweight personal Watchlist persisted in Vesper preferences (triggers live Home shelf refresh). */
final class Watchlist {
    static final String PREF_KEY = "watchlist_v1";

    private Watchlist() {}

    static List<Nuvio.Item> load(Context c) {
        return read(U.prefs(c).getString(PREF_KEY, ""));
    }

    /** The titles in what {@link #write} wrote (Recently opened keeps its own the same way). */
    static List<Nuvio.Item> read(String raw) {
        List<Nuvio.Item> out = new ArrayList<>();
        try {
            if (TextUtils.isEmpty(raw)) return out;
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Nuvio.Item it = new Nuvio.Item();
                it.pkg = U.NUVIO;
                it.tmdbId = o.optLong("id");
                it.type = o.optString("type", "movie");
                it.imdbId = storedImdb(o.optString("imdb", null), it.tmdbId);
                it.title = o.optString("title", "");
                it.year = o.optString("year", null);
                it.rating = o.optString("rating", null);
                it.genre = o.optString("genre", null);
                it.desc = o.optString("desc", null);
                it.poster = o.optString("poster", null);
                it.thumb = o.optString("thumb", null);
                it.posterTall = o.optString("tall", null);
                it.logo = o.optString("logo", null);
                if (!TextUtils.isEmpty(it.title)) out.add(it);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    /**
     * The id a saved title opens by: its IMDb id, else "tmdb:<id>" when it has a TMDB id. A title known only by name
     * has none, so the player app is asked after a lookup instead of with "tmdb:0" (which 1.4 wrote for such a title).
     */
    static String storedImdb(String stored, long tmdbId) {
        if (stored != null && !stored.isEmpty() && !stored.startsWith("tmdb:")) return stored;
        return tmdbId > 0 ? "tmdb:" + tmdbId : null;
    }

    static boolean contains(Context c, Nuvio.Item it) {
        if (it == null) return false;
        Ident who = Ident.of(it);
        for (Nuvio.Item x : load(c)) if (who.same(Ident.of(x))) return true;
        return false;
    }

    /** The same title (see {@link Ident#same}). */
    static boolean same(Nuvio.Item a, Nuvio.Item b) {
        return Ident.of(a).same(Ident.of(b));
    }

    /**
     * Who a title is, as the Watchlist tells titles apart, kept as it was when it was read: a lookup that fills in
     * a copy's ids later doesn't change it.
     */
    static final class Ident {
        final String imdb, kind, name, year;
        final long tmdb;

        private Ident(String imdb, long tmdb, String kind, String name, String year) {
            this.imdb = imdb;
            this.tmdb = tmdb;
            this.kind = kind;
            this.name = name;
            this.year = year;
        }

        static Ident of(Nuvio.Item it) {
            String imdb = it.imdbId != null && it.imdbId.matches("tt\\d+") ? it.imdbId : null;
            long tmdb = it.tmdbId > 0 ? it.tmdbId : Math.max(0L, it.matchId);
            String name = it.title == null ? "" : it.title.trim().toLowerCase(java.util.Locale.ROOT);
            return new Ident(imdb, tmdb, kindOf(it), name, yearOf(it.year));
        }

        /**
         * The same title: by IMDb id when both have one (the same id under another name is one title, two ids are
         * two), else by TMDB id and kind when both have one. Only then by name: of the same kind (a film isn't the
         * series of the same name), and of the same year when both say.
         */
        boolean same(Ident o) {
            if (o == null) return false;
            if (imdb != null && o.imdb != null) return imdb.equals(o.imdb);
            if (tmdb > 0 && o.tmdb > 0) return tmdb == o.tmdb && kind.equals(o.kind);
            if (name.isEmpty() || !name.equals(o.name) || !kind.equals(o.kind)) return false;
            return year == null || o.year == null || year.equals(o.year);
        }

        /** "movie" or "series": its type, else what it was matched as on TMDB (a film when neither says). */
        static String kindOf(Nuvio.Item it) {
            String t = !empty(it.type) ? it.type : "tv".equals(it.matchType) ? "series" : "movie";
            return "series".equals(t) || "tv".equals(t) || "show".equals(t) ? "series" : "movie";
        }

        /** The year it starts with ("2021" of "2021-03-04" or "2021–2023"), or null. */
        static String yearOf(String y) {
            if (y == null) return null;
            y = y.trim();
            if (y.length() < 4) return null;
            for (int i = 0; i < 4; i++) if (y.charAt(i) < '0' || y.charAt(i) > '9') return null;
            return y.substring(0, 4);
        }
    }

    /** How a change of the Watchlist ended (see {@link #add} and {@link #remove}). */
    enum Result {
        /** Saved now. */
        SAVED,
        /** It was in the Watchlist already (saved meanwhile, from Details say): nothing changed. */
        ALREADY_SAVED,
        /** Removed now. */
        REMOVED,
        /** It wasn't in the Watchlist (removed meanwhile): nothing changed. */
        NOT_SAVED,
        /** Another profile is on now, or a backup was restored, since the press: nothing changed anywhere. */
        PROFILE_CHANGED,
        /** Nothing to save (no title), or it couldn't be written. */
        FAILED
    }

    /** Told on the main thread how a change ended. */
    interface Done {
        void done(Result result);
    }

    /** What the Save button shows for a title (see {@link #state} and {@link #saveLabel}). */
    enum State { SAVING, REMOVING, SAVED, NOT_SAVED }

    /**
     * The changes under way, each with the profile it was asked on as that was then (its revision and id): a press
     * on another profile, or after a restore, never joins one of another's or sees it, and one's end ends only
     * itself. Plain Java, so the host checks can run it; on the TV it's used on the main thread only.
     */
    static final class Pending {
        /** One change under way: the title as it was at the press (see {@link Ident}), and who waits for the end. */
        static final class Op {
            final boolean add;
            final Nuvio.Item pressed;
            final Ident who;
            final int rev;
            final String profile;
            final List<Done> waiting = new ArrayList<>();

            Op(boolean add, Nuvio.Item pressed, ProfileSnapshot asked) {
                this.add = add;
                this.pressed = pressed;
                this.who = Ident.of(pressed);
                this.rev = asked.rev;
                this.profile = asked.id;
            }

            boolean is(boolean add, Nuvio.Item it, Ident whoNow, ProfileSnapshot now) {
                return this.add == add && ForYou.sameProfile(rev, profile, now.rev, now.id)
                        && (pressed == it || who.same(whoNow));
            }
        }

        private final List<Op> ops = new ArrayList<>();

        private Op find(boolean add, Nuvio.Item it, ProfileSnapshot now) {
            if (it == null || now == null) return null;
            Ident who = Ident.of(it);
            for (Op o : ops) if (o.is(add, it, who, now)) return o;
            return null;
        }

        /** Whether this title is being saved ({@code add}) or removed on the profile {@code now}. */
        boolean busy(boolean add, Nuvio.Item it, ProfileSnapshot now) {
            return find(add, it, now) != null;
        }

        /** If this title is being saved ({@code add}) or removed on {@code now}: {@code done} (may be null) is told the end, and true. */
        boolean join(boolean add, Nuvio.Item it, ProfileSnapshot now, Done done) {
            Op o = find(add, it, now);
            if (o == null) return false;
            if (done != null) o.waiting.add(done);
            return true;
        }

        /** SAVING or REMOVING when one is under way on {@code now} ({@code whenDone}, may be null, is told its end); else null. */
        State state(Nuvio.Item it, ProfileSnapshot now, Done whenDone) {
            if (join(true, it, now, whenDone)) return State.SAVING;
            if (join(false, it, now, whenDone)) return State.REMOVING;
            return null;
        }

        /** Call when it's asked: {@code pressed}'s ids are read here, before a lookup can fill in a copy's. */
        Op begin(boolean add, Nuvio.Item pressed, ProfileSnapshot asked, Done done) {
            Op o = new Op(add, pressed, asked);
            if (done != null) o.waiting.add(done);
            ops.add(o);
            return o;
        }

        /** {@code o} ended: no longer under way (a label asked from here on shows the Watchlist), then all who wait are told. */
        void end(Op o, Result r) {
            if (!ops.remove(o)) return;
            for (Done d : o.waiting) d.done(r);
        }

        int size() {
            return ops.size();
        }
    }

    /** The Watchlist and whose it is, as the changes read and write them (the TV's prefs; a fake in the host checks). */
    interface Store {
        int profileRevision();

        String profileId();

        List<Nuvio.Item> load();

        void save(List<Nuvio.Item> list);
    }

    /** Fills in a copy from an add-on list before it's saved (its TMDB id and pictures); may take a while. */
    interface Lookup {
        void fill(Nuvio.Item copy);
    }

    /**
     * Makes every change to the Watchlist: the TV has one (see {@link #changes}), the host checks theirs, with a
     * Watchlist in memory. Asked on the main thread, which never waits for any of it. A title from an add-on list is
     * looked up on {@code io} first. Then each change is made on {@code writer}, one at a time in the order they
     * come, in one step while holding {@code lock} (Profiles' lock, which a profile switch and a backup restore
     * hold while they put another Watchlist in place): still the profile it was asked on, read, change, write. So no
     * change writes an older Watchlist back over another's, or lands in another profile's. Then {@code main} is told.
     */
    static final class Changes {
        private final java.util.concurrent.Executor io, writer, main;
        private final Object lock;
        private final Store store;
        private final Lookup lookup;
        /** Main thread only. */
        final Pending pending = new Pending();

        Changes(java.util.concurrent.Executor io, java.util.concurrent.Executor writer, java.util.concurrent.Executor main,
                Object lock, Store store, Lookup lookup) {
            this.io = io;
            this.writer = writer;
            this.main = main;
            this.lock = lock;
            this.store = store;
            this.lookup = lookup;
        }

        /**
         * Saves {@code it} to the Watchlist of the profile {@code asked} (a copy made now: see {@link #forSave}). A
         * title from an add-on list is looked up on TMDB first, for its TMDB id (For you can use it then) and TMDB's
         * pictures in place of the add-on's own that can't be saved (see {@link #save}). The same title pressed again
         * on the same profile while it's being saved starts nothing; its {@code done} is told when the first ends.
         */
        void add(Nuvio.Item it, final ProfileSnapshot asked, Done done) {
            if (it == null || empty(it.title) || asked == null) {
                if (done != null) done.done(Result.FAILED);
                return;
            }
            if (pending.join(true, it, asked, done)) return;
            final Nuvio.Item copy = forSave(it);
            final Pending.Op op = pending.begin(true, it, asked, done);
            final Runnable write = () -> {
                Result r;
                try {
                    r = commitAdd(lock, store, copy, asked.rev, asked.id);
                } catch (Throwable e) {
                    r = Result.FAILED;
                }
                tell(op, r);
            };
            try {
                if (it.addonArt && lookup != null) {
                    io.execute(() -> {
                        try {
                            lookup.fill(copy); // nothing when its TMDB id is known; its pictures either way
                        } catch (Throwable ignored) {
                            // saved by name and IMDb id then, with the pictures it could keep
                        }
                        try {
                            writer.execute(write);
                        } catch (RuntimeException e) {
                            tell(op, Result.FAILED);
                        }
                    });
                } else {
                    writer.execute(write);
                }
            } catch (RuntimeException e) {
                pending.end(op, Result.FAILED);
            }
        }

        /** Removes {@code it} (as it is now: see {@link Ident}) from the Watchlist of the profile {@code asked}. */
        void remove(Nuvio.Item it, final ProfileSnapshot asked, Done done) {
            if (it == null || asked == null) {
                if (done != null) done.done(Result.FAILED);
                return;
            }
            if (pending.join(false, it, asked, done)) return;
            final Ident who = Ident.of(it);
            final Pending.Op op = pending.begin(false, it, asked, done);
            try {
                writer.execute(() -> {
                    Result r;
                    try {
                        r = commitRemove(lock, store, who, asked.rev, asked.id);
                    } catch (Throwable e) {
                        r = Result.FAILED;
                    }
                    tell(op, r);
                });
            } catch (RuntimeException e) {
                pending.end(op, Result.FAILED);
            }
        }

        private void tell(final Pending.Op op, final Result r) {
            main.execute(() -> pending.end(op, r));
        }
    }

    private static Changes changes;

    /** Every change to the Watchlist and to Recently opened is written here, one at a time. */
    static final java.util.concurrent.ExecutorService WRITER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "vesper-watchlist");
        t.setDaemon(true);
        return t;
    });

    /** The TV's changes: its prefs, Profiles' lock, a writer thread of their own. Main thread. */
    private static Changes changes(Context c) {
        if (changes == null) {
            final Context app = c.getApplicationContext();
            changes = new Changes(U.IO, WRITER, U.MAIN::post, Profiles.class, prefsStore(app), copy -> {
                Streaming.resolveTmdb(app, copy); // nothing when its TMDB id is known
                Streaming.fillTmdbArt(app, copy);  // its pictures, whether the id was looked up or known
            });
        }
        return changes;
    }

    /** The profile on now, read without waiting for a switch or restore that holds the lock (see {@link ProfileSnapshot#read}). */
    static ProfileSnapshot profileNow(Context c) {
        final Context app = c.getApplicationContext();
        return ProfileSnapshot.read(() -> Profiles.revision(app), () -> Profiles.activeId(app));
    }

    /**
     * Saves a title to the Watchlist of the profile on now (see {@link Changes#add}); main thread. {@code done} (may
     * be null) is told how it ended, on the main thread. "Saved" only once it's written: see {@link #state}.
     */
    static void add(Context c, Nuvio.Item it, Done done) {
        changes(c).add(it, profileNow(c), done);
    }

    /** Removes a title from the Watchlist of the profile on now (see {@link Changes#remove}); main thread. */
    static void remove(Context c, Nuvio.Item it, Done done) {
        changes(c).remove(it, profileNow(c), done);
    }

    /**
     * What the Save button shows for this title on the profile on now: being saved or removed (then
     * {@code whenDone}, may be null, is told the end), else whether it's in the Watchlist. Main thread.
     */
    static State state(Context c, Nuvio.Item it, Done whenDone) {
        State s = changes(c).pending.state(it, profileNow(c), whenDone);
        if (s != null) return s;
        return contains(c, it) ? State.SAVED : State.NOT_SAVED;
    }

    /** The Save button's label: "Saved" only once it's written, "+ Watchlist" only once it's gone. */
    static String saveLabel(State s) {
        switch (s) {
            case SAVING: return Tr.s(R.string.wl_saving);
            case REMOVING: return Tr.s(R.string.wl_removing);
            case SAVED: return Tr.s(R.string.wl_saved);
            default: return Tr.s(R.string.wl_save);
        }
    }

    /** Every label the Details pill can show, so it can keep the width of the longest (1.7.0). */
    static List<String> saveLabels() {
        List<String> out = new ArrayList<>();
        for (State st : State.values()) out.add(saveLabel(st));
        return out;
    }

    private static Store prefsStore(final Context app) {
        return new Store() {
            @Override public int profileRevision() { return Profiles.revision(app); }
            @Override public String profileId() { return Profiles.activeId(app); }
            @Override public List<Nuvio.Item> load() { return Watchlist.load(app); }
            @Override public void save(List<Nuvio.Item> list) { Watchlist.save(app, list); }
        };
    }

    /** Most titles kept in a Watchlist. */
    static final int MAX = 40;

    /**
     * The step that saves, in one go while holding {@code lock} (see {@link Changes}): still the profile it was
     * asked on, not in its Watchlist yet, then saved, newest first. Nothing else can change whose Watchlist it is,
     * or the Watchlist itself, between the check, the read and the write. May wait for a restore: never on the main
     * thread.
     */
    static Result commitAdd(Object lock, Store s, Nuvio.Item copy, int askedRev, String askedId) {
        synchronized (lock) {
            if (!ForYou.sameProfile(askedRev, askedId, s.profileRevision(), s.profileId())) return Result.PROFILE_CHANGED;
            List<Nuvio.Item> list = s.load();
            Ident who = Ident.of(copy);
            for (Nuvio.Item x : list) if (who.same(Ident.of(x))) return Result.ALREADY_SAVED;
            list.add(0, copy);
            while (list.size() > MAX) list.remove(list.size() - 1);
            s.save(list);
            return Result.SAVED;
        }
    }

    /** The step that removes, as {@link #commitAdd}: every entry that is the same title as {@code who}. */
    static Result commitRemove(Object lock, Store s, Ident who, int askedRev, String askedId) {
        synchronized (lock) {
            if (!ForYou.sameProfile(askedRev, askedId, s.profileRevision(), s.profileId())) return Result.PROFILE_CHANGED;
            List<Nuvio.Item> list = s.load();
            boolean removed = false;
            for (int i = list.size() - 1; i >= 0; i--) {
                if (who.same(Ident.of(list.get(i)))) {
                    list.remove(i);
                    removed = true;
                }
            }
            if (!removed) return Result.NOT_SAVED;
            s.save(list);
            return Result.REMOVED;
        }
    }

    /** The profile revision and id, read as one. */
    static final class ProfileSnapshot {
        final int rev;
        final String id;

        ProfileSnapshot(int rev, String id) {
            this.rev = rev;
            this.id = id;
        }

        /**
         * Reads both without waiting for a lock (the main thread reads it, and a restore may hold Profiles' lock for
         * a while): every change of the active profile or the profile list (a switch, a restore, an edit) moves the
         * revision on in the same write, and the revision only goes up, so a revision that's the same before and
         * after the id was read means both belong together. Read again otherwise. After a few tries (changes one
         * after another) it's the revision from before the last id read: older than the one on by then, so a change
         * asked with it is refused (PROFILE_CHANGED) rather than made on the wrong profile.
         */
        static ProfileSnapshot read(java.util.function.IntSupplier rev, java.util.function.Supplier<String> id) {
            int before = 0;
            String p = null;
            for (int i = 0; i < 4; i++) {
                before = rev.getAsInt();
                p = id.get();
                if (rev.getAsInt() == before) break;
            }
            return new ProfileSnapshot(before, p);
        }
    }

    /**
     * What a title from an add-on list saves: its own copy, with only the pictures that can go along (see
     * {@link #save}), so a lookup on TMDB can fill in the rest.
     */
    static Nuvio.Item forSave(Nuvio.Item it) {
        Nuvio.Item x = new Nuvio.Item();
        x.pkg = it.pkg;
        x.tmdbId = it.tmdbId;
        x.matchId = it.matchId;
        x.matchType = it.matchType;
        x.guessed = it.guessed;
        x.type = it.type;
        x.imdbId = it.imdbId;
        x.title = it.title;
        x.episode = it.episode;
        x.numbered = it.numbered;
        x.year = it.year;
        x.rating = it.rating;
        x.genre = it.genre;
        x.desc = it.desc;
        x.addonArt = it.addonArt;
        x.poster = it.wide != null ? it.wide : keepArt(it, it.poster); // TMDB's large one for a Continue watching title
        x.thumb = keepArt(it, it.thumb);
        x.posterTall = keepArt(it, it.posterTall);
        x.logo = keepArt(it, it.logo);
        return x;
    }

    /**
     * A picture link that can be saved. An add-on's pictures stay only on public picture hosts: others can hold the
     * add-on user's own key or settings (rating posters, an add-on's own poster links), and the Watchlist goes
     * along in every backup.
     */
    private static String keepArt(Nuvio.Item it, String url) {
        if (empty(url)) return null; // not TextUtils: the host checks save copies too
        return !it.addonArt || Addons.publicArt(url) ? url : null;
    }

    private static void save(Context c, List<Nuvio.Item> list) {
        String text = write(list);
        if (text != null) U.prefs(c).edit().putString(PREF_KEY, text).apply();
    }

    /** Null when it can't be written. */
    static String write(List<Nuvio.Item> list) {
        try {
            JSONArray a = new JSONArray();
            for (Nuvio.Item it : list) {
                JSONObject o = new JSONObject();
                o.put("id", it.doubtful() ? 0 : it.tmdbId > 0 ? it.tmdbId : it.matchId); // a saved id counts as sure later on
                o.put("type", !TextUtils.isEmpty(it.type) ? it.type : ("tv".equals(it.matchType) ? "series" : "movie"));
                if (!TextUtils.isEmpty(it.imdbId)) o.put("imdb", it.imdbId);
                o.put("title", it.title);
                if (!TextUtils.isEmpty(it.year)) o.put("year", it.year);
                if (!TextUtils.isEmpty(it.rating)) o.put("rating", it.rating);
                if (!TextUtils.isEmpty(it.genre)) o.put("genre", it.genre);
                if (!TextUtils.isEmpty(it.desc)) o.put("desc", it.desc);
                String poster = keepArt(it, it.poster), thumb = keepArt(it, it.thumb);
                String tall = keepArt(it, it.posterTall), logo = keepArt(it, it.logo);
                if (poster != null) o.put("poster", poster);
                if (thumb != null) o.put("thumb", thumb);
                if (tall != null) o.put("tall", tall);
                if (logo != null) o.put("logo", logo);
                a.put(o);
            }
            return a.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    /** TextUtils.isEmpty, also on the host JVM (the checks compare titles with {@link #same}). */
    private static boolean empty(String s) {
        return s == null || s.isEmpty();
    }
}
