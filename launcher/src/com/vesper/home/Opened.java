package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Recently opened (1.9.2): the last films and series opened from Vesper, in Continue watching's place for a
 * player that never tells the TV what you're watching. Opened isn't watched: it says nothing about how far you got, and
 * only this shelf reads it, not Details, For you or the spotlight. Stored as the Watchlist is, per profile.
 */
final class Opened {
    static final String PREF_KEY = "opened_v1";
    static final int MAX = 12;

    private Opened() {}

    /**
     * Whether it takes Continue watching's place. {@code read}: the TV's list was looked at; {@code empty}: nothing in
     * it to show; {@code shares}: the player has put a title there before, so empty means you finished everything.
     */
    static boolean shows(boolean on, boolean read, boolean empty, boolean shares) {
        return on && read && empty && !shares;
    }

    /**
     * Whether an empty list is really empty: it was read, with your access ({@code allowed}); Android may answer
     * without it, with nothing in it. A TV that can't give access at all ({@code here} false) has nothing to read.
     */
    static boolean looked(boolean here, boolean allowed, boolean failed) { return !here || allowed && !failed; }

    /** Android's TV provider is here and access to it is something you can allow: not on a Fire TV, or an Android without it. */
    static boolean listHere(Context c) {
        PackageManager pm = c.getPackageManager();
        if (SettingsActivity.isFireTv(android.os.Build.MANUFACTURER, pm.hasSystemFeature("amazon.hardware.fire_tv"))) return false;
        return grantable(pm);
    }

    /** The second half of that, as Settings asks it too when Android turned the request down. */
    static boolean grantable(PackageManager pm) {
        try {
            int base = pm.getPermissionInfo("android.permission.READ_TV_LISTINGS", 0).protectionLevel & PermissionInfo.PROTECTION_MASK_BASE;
            return base == PermissionInfo.PROTECTION_DANGEROUS && pm.resolveContentProvider(android.media.tv.TvContract.AUTHORITY, 0) != null;
        } catch (PackageManager.NameNotFoundException e) { // an Android without it
            return false;
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * You gave Vesper access to that list. The older READ_EPG_DATA doesn't count: Android 14 gives that to every app
     * that asks, without a question, and then answers with an empty list.
     */
    static boolean allowed(Context c) {
        return c.checkSelfPermission("android.permission.READ_TV_LISTINGS") == PackageManager.PERMISSION_GRANTED;
    }

    /** {@code it} opened now: at the front, in there once, {@link #MAX} at most. */
    static List<Nuvio.Item> with(List<Nuvio.Item> list, Nuvio.Item it) {
        List<Nuvio.Item> out = without(list, it);
        out.add(0, it);
        while (out.size() > MAX) out.remove(out.size() - 1);
        return out;
    }

    static List<Nuvio.Item> without(List<Nuvio.Item> list, Nuvio.Item it) {
        List<Nuvio.Item> out = new ArrayList<>();
        for (Nuvio.Item x : list) if (!Watchlist.same(x, it)) out.add(x);
        return out;
    }

    /** The apps that ever shared a title, with {@code now}'s: null when it has them all already (Apps.fillOff's text). */
    static String sharing(String saved, Set<String> now) {
        Set<String> all = Apps.fillOff(saved);
        return all.addAll(Apps.fillOff(Apps.fillOffText(now))) ? Apps.fillOffText(all) : null;
    }

    static List<Nuvio.Item> load(Context c) {
        return Watchlist.read(U.prefs(c).getString(PREF_KEY, ""));
    }

    /** What Home puts in Continue watching's place, which is {@code empty} or not. */
    static List<Nuvio.Item> shelf(Context c, boolean read, boolean empty) {
        SharedPreferences p = U.prefs(c);
        boolean shares = Apps.fillOff(p.getString(U.P_CW_SHARED, "")).contains(U.playerPkg(c));
        return shows(p.getBoolean(U.P_OPENED, true), read, empty, shares) ? load(c) : new ArrayList<Nuvio.Item>();
    }

    /** The apps with a title in the TV's list now: remembered, on this TV only. */
    static void noteSharing(Context c, Set<String> pkgs) {
        SharedPreferences p = U.prefs(c);
        String all = sharing(p.getString(U.P_CW_SHARED, ""), pkgs);
        if (all != null) p.edit().putString(U.P_CW_SHARED, all).apply();
    }

    /** A title goes to a player. Nothing is kept with the switch off. */
    static void note(Context c, Nuvio.Item it) {
        if (it.title == null || it.title.trim().isEmpty() || !U.prefs(c).getBoolean(U.P_OPENED, true)) return;
        final Nuvio.Item copy = Watchlist.forSave(it);
        change(c, list -> with(list, copy));
    }

    static void remove(Context c, Nuvio.Item it) { change(c, list -> without(list, it)); }

    static void clear(Context c) { change(c, list -> new ArrayList<Nuvio.Item>()); }

    private interface Change { List<Nuvio.Item> on(List<Nuvio.Item> list); }

    /** As the Watchlist's changes: off the main thread, in order, and only while it's still this profile's. */
    private static void change(Context c, final Change what) {
        final Context app = c.getApplicationContext();
        final Watchlist.ProfileSnapshot asked = Watchlist.profileNow(app);
        Watchlist.WRITER.execute(() -> {
            synchronized (Profiles.class) {
                if (!ForYou.sameProfile(asked.rev, asked.id, Profiles.revision(app), Profiles.activeId(app))) return;
                String text = Watchlist.write(what.on(load(app)));
                if (text != null) U.prefs(app).edit().putString(PREF_KEY, text).apply();
            }
        });
    }
}
