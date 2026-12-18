package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Where the spotlight's titles come from (Settings › Titles from, per profile; 1.8.0, GitHub #4): Vesper's picks
 * ({@link Streaming#trending}), or one list of your own, in its own order: Continue watching, the Watchlist or a list
 * of one of your add-ons. While that list is empty, or can't be read, Vesper's picks show.
 */
final class SpotSource {
    private SpotSource() {}

    /** The two lists Vesper keeps itself; "" is Vesper's picks, anything else an add-on list's {@link Addons.HomeList#key}. */
    static final String PICKS = "", CW = "cw", WL = "wl";

    static String of(SharedPreferences p) {
        return p.getString(U.P_SPOT_SOURCE, PICKS);
    }

    static boolean isAddonList(String src) {
        return !PICKS.equals(src) && !CW.equals(src) && !WL.equals(src);
    }

    /**
     * Whether a list of your own is picked that can have titles. An add-on list that's gone for good (its add-on was
     * removed, or no longer has it) counts as Vesper's picks; one that isn't read yet counts as yours.
     */
    static boolean own(Context c) {
        String src = of(U.prefs(c));
        if (!isAddonList(src)) return !PICKS.equals(src);
        List<String> kept = Addons.keepPicked(c, Collections.singletonList(src));
        return kept == null || !kept.isEmpty();
    }

    /** What Settings calls the source picked now. */
    static String name(Context c) {
        if (!own(c)) return Tr.s(R.string.spot_source_picks);
        String src = of(U.prefs(c));
        if (CW.equals(src)) return Tr.s(R.string.hm_cw);
        if (WL.equals(src)) return Tr.s(R.string.hm_watchlist);
        Addons.HomeList h = Addons.homeList(c, src);
        return h != null ? h.name : Tr.s(R.string.addon_not_loaded);
    }

    /** A list's titles as the spotlight shows them: those with a picture, each once, with the line above the title. */
    static List<Nuvio.Item> titles(String src, List<Nuvio.Item> from) {
        List<Nuvio.Item> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Nuvio.Item it : from) {
            if (it == null || picture(it) == null || !seen.add(HomeActivity.trendKey(it))) continue;
            it.spot = CW.equals(src) ? Nuvio.Resume.heroLabel(it.watchNextType)
                    : WL.equals(src) ? Tr.s(R.string.hm_watchlist) : it.channel;
            out.add(it);
        }
        return out;
    }

    /** A title's full-screen picture: a real backdrop before a portrait poster (see {@link Addons#wideBackdrop}); else null. */
    static String picture(Nuvio.Item it) {
        String wide = Addons.wideBackdrop(it);
        if (wide != null) return wide;
        if (it.poster != null && !it.poster.isEmpty()) return it.poster;
        return it.thumb == null || it.thumb.isEmpty() ? null : it.thumb;
    }

    /** What the spotlight shows of these titles: a list read again that shows the same leaves it alone. */
    static String sig(List<Nuvio.Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Nuvio.Item it : items) {
            sb.append(HomeActivity.trendKey(it)).append('|').append(it.title).append('|').append(it.spot).append('|')
                    .append(it.episode).append('|').append(it.positionMs).append('|').append(picture(it)).append(';');
        }
        return sb.toString();
    }

    /**
     * The spotlight's titles for Vesper as the TV's screensaver, which runs without Home: the same source, read here.
     * On a background thread.
     */
    static List<Nuvio.Item> forScreensaver(Context app) {
        SharedPreferences p = U.prefs(app);
        String src = of(p);
        List<Nuvio.Item> from = new ArrayList<>();
        if (CW.equals(src)) {
            from = HomeActivity.readContinue(app, U.nuvioPkg(app), p.getBoolean(U.P_HERO_FILL, true)).continueWatching;
        } else if (WL.equals(src)) {
            from = Watchlist.load(app);
        } else if (!TextUtils.isEmpty(src)) {
            Addons.warm(app);
            Addons.HomeList h = Addons.homeList(app, src);
            if (h != null) from = Addons.shelfItems(app, h, true);
        }
        List<Nuvio.Item> own = titles(src, from);
        return own.isEmpty() ? Streaming.trending(app) : own;
    }
}
