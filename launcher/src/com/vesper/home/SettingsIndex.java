package com.vesper.home;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Every setting Settings can jump to, defined once: Settings builds its rows from these titles and help lines, and
 * Search settings looks through them (title, help and a few other words people use). Plain Java, for the host checks.
 * Only fixed wording goes in here: never a value, so no key, token, playlist or add-on link can ever be found.
 */
final class SettingsIndex {
    private SettingsIndex() {}

    /** One setting. {@code id} never changes once shipped; the title and help may. */
    static final class Def {
        final String id, cat, title, help, words;
        /** The row's tag in Settings ("|" between alternatives; null: the page's first row or the theme in use). */
        final String tag;
        /** The row that has to be on first for this one to show (another Def's id), and what to tell you then. */
        final String parent, needs;
        /** Only on some devices: "shield" or "xgimi"; null for all. */
        final String only;
        final String[] titleWords, otherWords, helpWords;
        final String titleNorm;

        Def(String id, String cat, String title, String tag, String help, String words, String parent, String needs, String only) {
            this.id = id;
            this.cat = cat;
            this.title = title;
            this.tag = tag;
            this.help = help;
            this.words = words == null ? "" : words;
            this.parent = parent;
            this.needs = needs;
            this.only = only;
            this.titleNorm = norm(title);
            this.titleWords = split(titleNorm);
            this.otherWords = split(norm(this.words));
            this.helpWords = split(norm(help));
        }

        /** What Search settings shows under the title: the page, then the help line. */
        String detail(String catLabel) {
            String h = help == null ? "" : help;
            return h.isEmpty() ? catLabel : catLabel + "  ·  " + h;
        }
    }

    private static final List<Def> DEFS = new ArrayList<>();

    private static Def def(String id, String cat, String title, String help, String words) {
        return add(new Def(id, cat, title, title, help, words, null, null, null));
    }

    private static Def add(Def d) {
        DEFS.add(d);
        return d;
    }

    // ---- Look & theme (personal)
    static final Def THEME = add(new Def("look.theme", "look", "Theme", null,
            "Colours your accents and the subtle tint of the glass", "colour color accent palette tint glass", null, null, null));
    static final Def ATMOSPHERE = add(new Def("look.atmosphere", "look", "Atmosphere", "Atmosphere:",
            "Off, Live Weather, Special Days, Christmas, Storm, Cosy, Cinema Night or Autumn",
            "animation particles snow rain mood effects ambience seasonal", null, null, null));
    static final Def BACKDROP = add(new Def("look.backdrop", "look", "Backdrop", "Backdrop",
            "What fills the screen behind Home: the film or series in focus, or your own wallpapers",
            "background art fanart picture image", null, null, null));
    static final Def WALLPAPERS = add(new Def("look.wallpapers", "look", "Your wallpapers", "Your wallpapers",
            "Your own pictures, added with Phone setup (QR). Shared by everyone on this TV",
            "photos pictures images background custom upload", null, null, null));

    static final Def REDUCED_MOTION = def("look.reduced_motion", "look", "Reduced motion",
            "Home changes in place: no gliding ring, card zoom, sliding shelves, smooth row scrolling or drifting backdrop",
            "animation accessibility calm still movement");

    // ---- Spotlight & For you (personal)
    static final Def SPOT_TYPE = def("spotlight.type", "spotlight", "Spotlight shows",
            "Choose films, series or both for Home", "movies films series tv shows hero banner");
    static final Def SPOT_RATING = def("spotlight.rating", "spotlight", "Minimum rating",
            "Keep lower-rated titles out of the spotlight", "score stars quality filter imdb tmdb");
    static final Def SPOT_SPEED = def("spotlight.speed", "spotlight", "Change title every",
            "Spotlight advances while More info has focus", "rotation interval speed seconds hero carousel");
    static final Def SPOT_REFRESH = def("spotlight.refresh", "spotlight", "New titles every",
            "How often the spotlight picks a fresh batch of titles", "refresh batch interval hours daily");
    static final Def LANGUAGE = def("spotlight.language", "spotlight", "Content language",
            "Language for TMDB titles, descriptions, logos and search (falls back to English if unavailable)",
            "translation locale dutch nederlands french german spanish italian");
    static final Def MIX_FY = def("spotlight.mix_fy", "spotlight", "Mix For you in spotlight",
            "Weave personalized picks from what you watch and save into the Home spotlight", "recommendations personal");
    static final Def FOR_YOU = def("spotlight.for_you", "spotlight", "For you picks",
            "Show personalized TMDB recommendations alongside your Watchlist (built on your TV)",
            "recommendations suggestions personal");
    static final Def SHELF_LISTS = def("spotlight.shelf_lists", "spotlight", "Lists from add-ons",
            "Up to 3 film or series lists from your add-ons as more sides of the Watchlist shelf; "
                    + "its first tile switches. Your add-ons are under Apps & sources",
            "watchlist shelf catalogs sides addons");

    // ---- Profiles
    static final Def ADD_PROFILE = add(new Def("profiles.add", "profiles", "Add profile", "+ Add profile",
            "Create a profile with its own Watchlist, For you, Continue watching, theme & language",
            "people family person user account new", null, null, null));
    static final Def PROFILE_WAKE = add(new Def("profiles.wake", "profiles", "Ask who’s watching on wake",
            "Ask who’s watching on wake",
            "Show the profile picker when the TV starts or wakes from standby. It waits for your pick; Back keeps the current profile",
            "picker startup standby chooser", "profiles.add", "Add a second profile first", null));
    static final Def PROFILE_BACKUP = def("profiles.backup", "profiles", "Backup & restore (QR)",
            "Export or restore all settings, profiles, watchlists and avatar photos as a single file on your phone",
            "export import save phone file");

    // ---- Layout & weather
    static final Def DOCK = def("layout.dock", "layout", "Cinema Dock layout",
            "Floating glass dock; press Down for Continue watching and services", "classic layout style home");
    static final Def APPS_FIRST = add(new Def("layout.apps_first", "layout", "Apps row first", "Apps row first",
            "In Classic layout, put apps above streaming services", "order classic services rows",
            "layout.dock", "Turn off Cinema Dock layout first", null));
    static final Def POSTER_LABELS = def("layout.poster_labels", "layout", "Poster labels",
            "Show title and year when a poster has focus", "titles year captions names");
    static final Def EDGE = def("layout.edge", "layout", "Screen edge margin", null,
            "overscan safe area cropped border padding edges");
    static final Def CLOCK_24H = def("layout.clock_24h", "layout", "24-hour clock",
            "Show 13:00 instead of 1:00 PM", "time format am pm 12 hour");
    static final Def INTRO = def("layout.intro", "layout", "Welcome animation",
            "A short starry Vesper welcome when the TV turns on, then Home by itself. Any button skips it",
            "intro startup start splash boot logo stars sky welcome turn on");
    static final Def ART_COLOURS = def("layout.art_colours", "layout", "Colours from artwork",
            "Subtle artwork colour across the glass and section labels", "color tint accent dynamic");
    static final Def BRIGHT = def("layout.bright", "layout", "Brighter service backdrops",
            "Show service poster walls with a lighter shade", "brightness shade dim posters walls");
    static final Def EVENING = def("layout.evening", "layout", "Evening mode",
            "After sunset the artwork dims and warms, and the spotlight slows to 20 s unless you picked its speed",
            "night dim warm sunset bedtime");
    static final Def AMBIENT_ART = add(new Def("layout.ambient_art", "layout", "Art-Frame backdrop rotation",
            "Art-Frame backdrop rotation", "In Ambient mode, crossfade cinema stills every 60 seconds",
            "stills idle", "device.ambient", "Set Ambient mode after first", null));
    static final Def AMBIENT_CLOCK = add(new Def("layout.ambient_clock", "layout", "Clock in ambient mode",
            "Clock in ambient mode", "A dimmed, gently shifting clock and weather while idle",
            "idle time", "device.ambient", "Set Ambient mode after first", null));
    static final Def REGION = def("layout.region", "layout", "Content region",
            "Local releases, titles made there and what streams there, in the spotlight and service pages (needs a TMDB key)",
            "country streaming availability local");
    static final Def WEATHER = def("layout.weather", "layout", "Weather", "Temperature next to the clock", "forecast");
    static final Def TEMP_UNIT = add(new Def("layout.temp_unit", "layout", "Temperature", "Temperature",
            "Choose Celsius (°C) or Fahrenheit (°F) for weather", "units degrees",
            "layout.weather", "Turn on Weather first", null));
    static final Def WEATHER_PLACE = add(new Def("layout.weather_place", "layout", "Weather location", "Weather location",
            "Set your city manually if automatic IP location isn't working, or use Automatic", "city place town",
            "layout.weather", "Turn on Weather first", null));

    // ---- Apps & sources
    static final Def CHECKLIST = def("sources.checklist", "sources", "Setup checklist",
            "Check TMDB key, default home, Home button and Nuvio in one place", "getting started steps");
    static final Def PHONE_SETUP = def("sources.phone_setup", "sources", "Phone setup (QR)",
            "Set up TMDB, weather city, custom app icons, wallpapers, add-ons, your Live TV playlist, or NextDNS over Wi-Fi",
            "qr code phone upload");
    static final Def ICON_PACK = def("sources.icon_pack", "sources", "Icon pack",
            "Icons from an icon pack app for your apps on Home and in All apps. Icons you upload with Phone setup still come first",
            "app icons");
    static final Def TMDB_KEY = def("sources.tmdb_key", "sources", "TMDB API key",
            "Paste either TMDB's short 32-char API Key or long Read Access Token", "token");
    static final Def PLAYER = def("sources.player", "sources", "Player app",
            "Default app for opening titles (Auto, any installed Nuvio fork, or Stremio)", "open with default play");
    static final Def FILL = def("sources.fill", "sources", "Fill in from other apps",
            "Add available titles from YouTube, Prime Video and other apps", "watch next");
    static final Def HIDDEN_CW = def("sources.hidden_cw", "sources", "Show hidden Continue watching",
            "Restore titles you hid from Continue watching", "unhide restore");
    static final Def HIDDEN_FY = def("sources.hidden_fy", "sources", "Show hidden For you titles",
            "Restore titles you marked Not interested", "unhide restore");
    static final Def CW_ACCESS = def("sources.cw_access", "sources", "Continue watching access",
            "Whether Vesper may read Continue watching from Nuvio and your other apps", "nuvio permission progress");
    static final Def ADDONS = def("sources.addons", "sources", "Add-ons",
            "Stremio-compatible add-ons: the links Stremio and Nuvio use, read by Vesper itself. TV add-ons add channels to "
                    + "Live TV, list add-ons fill the Watchlist shelf. Add them with Phone setup (QR)",
            "addons catalogs extensions");
    static final Def SHELF = def("sources.shelf", "sources", "Lists on the Watchlist shelf",
            "Up to 3 film or series lists from your add-ons as more sides of the Watchlist shelf. Each profile picks its own; "
                    + "also under Spotlight & For you",
            "sides catalogs");
    static final Def HIDDEN_APPS = def("sources.hidden_apps", "sources", "Show hidden apps again", null, "unhide restore");
    static final Def HIDDEN_SERVICES = def("sources.hidden_services", "sources", "Show hidden services again", null,
            "unhide restore streaming");

    // ---- Live TV
    static final Def GUIDE = def("livetv.guide", "livetv", "Open TV guide",
            "Channels and listings from your playlist or Live TV add-on", "epg channels listings");
    static final Def LIVE_HOME = def("livetv.home", "livetv", "Live TV on Home",
            "Show Live TV in the dock (or the services row in Classic layout). Off, the guide still opens from here", "dock");
    static final Def PLAYLIST = def("livetv.playlist", "livetv", "My playlist",
            "Your own M3U list as a source in the TV guide. Add it with Phone setup (QR)", "m3u iptv channels xmltv epg");
    static final Def TV_ADDONS = def("livetv.addons", "livetv", "TV add-ons",
            "Channel lists from your add-ons show up in the guide next to your playlist. Add them with Phone setup (QR)",
            "addons channels");
    static final Def NUVIO_LIVE = def("livetv.nuvio", "livetv", "Install Live TV in Nuvio",
            "Adds the add-on with the \u201cTV GUIDE\u201d link to the Nuvio profile in use", "addon");

    // ---- Device & storage
    static final Def CACHES = def("device.caches", "device", "Clear app caches",
            "Shows free space; press OK to clear every app's cache", "storage space free memory disk internal");
    static final Def BIGGEST = def("device.biggest", "device", "Show biggest apps", null, "storage app sizes space");
    static final Def HOME_SCREEN = def("device.home_screen", "device", "Home screen", null, "launcher default google tv");
    static final Def DNS = def("device.dns", "device", "Ad & tracker blocking", null, "nextdns dns ads trackers privacy");
    static final Def POWER = add(new Def("device.power", "device", "Power button", "Power button", null,
            "shutdown standby projector", null, null, "xgimi"));
    static final Def NETFLIX = add(new Def("device.netflix", "device", "Disable Netflix button", "Disable Netflix button",
            "The remote's Netflix button keeps you where you are instead of opening Netflix", "remote key",
            null, null, "shield"));
    static final Def ANIMATION = def("device.animation", "device", "Animation speed", null, "animations fast transitions");
    static final Def TV_RECS = def("device.tv_recs", "device", "Google TV recommendations", null, "background service memory");
    static final Def DEFAULT_HOME = def("device.default_home", "device", "Default home app (no PC)",
            "Use Android's built-in chooser so your TV boots into Vesper without Network debugging", "launcher boot");
    static final Def HOME_BUTTON = def("device.home_button", "device", "Home button (Accessibility)",
            "Turn on Vesper Home button under Accessibility so the remote Home button opens Vesper (no PC needed)", "remote");
    static final Def AMBIENT = def("device.ambient", "device", "Ambient mode after",
            "Set to Never to let your TV\u2019s own screensaver start instead", "screensaver idle timeout");
    static final Def NETWORK = def("device.network", "device", "Network", "Wi-Fi and Ethernet settings", "wifi internet");
    static final Def SYSTEM = add(new Def("device.system", "device", "System settings",
            "Shield settings|Projector settings|System settings", "Display, sound, network and apps",
            "android picture sound display keystone projector", null, null, null));
    static final Def UNINSTALL = def("device.uninstall", "device", "Uninstall Vesper",
            "Safely restores Google's home screen and accessibility first, then opens Android's uninstall screen", "remove");

    // ---- Backup & updates
    static final Def BACKUP_CARD = def("backup.phone", "backup", "Phone setup & backup",
            "Scan a QR code on your phone over Wi-Fi to back up or restore all settings, profiles, watchlists and avatar photos.",
            "qr export import restore passphrase");
    static final Def AUTO_UPDATE = def("backup.auto_update", "backup", "Check for updates",
            "Quietly check GitHub once a day for new Vesper versions", "update version daily");
    static final Def WHATS_NEW = def("backup.whats_new", "backup", "What’s new",
            "The highlights of this Vesper version", "changelog release notes");
    static final Def ABOUT = def("backup.about", "backup", "About & updates", null, "version update install");

    // ---- the rail's footer
    static final Def SLEEP = def("rail.sleep", "rail", "Sleep timer",
            "This device and the TV go to sleep: OK for 30, 60 or 90 minutes or after your film", "off bedtime");

    /** The settings, in Settings' own order. */
    static List<Def> defs() {
        return Collections.unmodifiableList(DEFS);
    }

    static Def byId(String id) {
        for (Def d : DEFS) if (d.id.equals(id)) return d;
        return null;
    }

    /** A category of the rail as a result of its own: Search settings shows it after the settings it holds. */
    static Def page(String catId, String label, String subtitle) {
        return new Def("page." + catId, catId, label, null, subtitle, "", null, null, null);
    }

    // ------------------------------------------------------------------ search

    /** Words that only carry the question ("how do I change the clock"): left out unless nothing else is left. */
    private static final Set<String> FILLER = new HashSet<>(Arrays.asList(
            "a", "an", "the", "to", "of", "for", "in", "on", "off", "my", "me", "i", "how", "do", "does", "can", "where",
            "what", "is", "are", "change", "set", "turn", "show", "find", "open", "settings", "setting", "please",
            "vesper", "and", "with", "it", "its", "you", "your"));

    /** Lower case, accents and punctuation gone, single spaces: "Wi-Fi & Ethernet" -> "wi fi ethernet". */
    static String norm(String s) {
        if (s == null) return "";
        String t = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        t = t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
        return t;
    }

    private static String[] split(String normed) {
        return normed.isEmpty() ? new String[0] : normed.split(" ");
    }

    /** The words of a query that count: fillers left out, unless they're all there is. */
    static List<String> tokens(String query) {
        String[] all = split(norm(query));
        List<String> out = new ArrayList<>();
        for (String w : all) if (!FILLER.contains(w)) out.add(w);
        if (out.isEmpty()) out.addAll(Arrays.asList(all));
        return out;
    }

    private static boolean starts(String[] words, String token) {
        for (String w : words) if (w.startsWith(token)) return true;
        return false;
    }

    private static boolean equal(String[] words, String token) {
        for (String w : words) if (w.equals(token)) return true;
        return false;
    }

    /** How well one word of the query fits; 0 when it doesn't fit at all (then the setting isn't a result). */
    private static int tokenScore(Def d, String token) {
        String[] forms = token.length() > 4 && token.endsWith("s")
                ? new String[] {token, token.substring(0, token.length() - 1)} : new String[] {token};
        int best = 0;
        for (String t : forms) {
            if (equal(d.titleWords, t)) best = Math.max(best, 7);
            else if (starts(d.titleWords, t)) best = Math.max(best, 6);
            else if (starts(d.otherWords, t)) best = Math.max(best, 4);
            else if (starts(d.helpWords, t)) best = Math.max(best, 2);
            else if (t.length() >= 4 && (d.titleNorm.contains(t) || String.join(" ", d.otherWords).contains(t))) {
                best = Math.max(best, 1);
            }
        }
        return best;
    }

    /** How well the whole query fits {@code d}; 0 when one of its words doesn't fit. */
    static int score(Def d, String query) {
        List<String> tokens = tokens(query);
        if (tokens.isEmpty()) return 0;
        int total = 0;
        for (String t : tokens) {
            int s = tokenScore(d, t);
            if (s == 0) return 0;
            total += s;
        }
        String q = norm(query);
        if (d.titleNorm.equals(q)) total += 7;
        else if (q.length() >= 2 && d.titleNorm.startsWith(q)) total += 5;
        else if (q.length() >= 3 && d.titleNorm.contains(q)) total += 3;
        return total;
    }

    /**
     * The best {@code max} results for {@code query} among {@code all}, best first; equal ones keep their order.
     * {@code device} is "shield", "xgimi" or "" (a setting only some devices have is left out elsewhere).
     */
    static List<Def> find(List<Def> all, String query, String device, int max) {
        List<int[]> scored = new ArrayList<>(); // {score, index}
        for (int i = 0; i < all.size(); i++) {
            Def d = all.get(i);
            if (d.only != null && !d.only.equals(device)) continue;
            int s = score(d, query);
            if (s > 0) scored.add(new int[] {s, i});
        }
        Collections.sort(scored, (a, b) -> a[0] != b[0] ? Integer.compare(b[0], a[0]) : Integer.compare(a[1], b[1]));
        List<Def> out = new ArrayList<>();
        for (int i = 0; i < scored.size() && out.size() < max; i++) out.add(all.get(scored.get(i)[1]));
        return out;
    }

    /** The tag to look for on screen for {@code d}: each alternative in turn. */
    static List<String> tags(Def d) {
        return d.tag == null ? Collections.<String>emptyList() : Arrays.asList(d.tag.split("\\|"));
    }

    private static final java.util.regex.Pattern LOOKS_SECRET = java.util.regex.Pattern.compile(
            "(?i)://|www\\.|@|\\.json|\\.m3u8?\\b|\\b[0-9a-f]{16,}\\b|\\beyJ");

    /** What's wrong with the definitions (empty when nothing): the host checks run this. */
    static List<String> check(List<Def> all, Set<String> cats) {
        List<String> bad = new ArrayList<>();
        Set<String> ids = new HashSet<>(), titles = new HashSet<>();
        for (Def d : all) {
            if (!d.id.matches("[a-z]+\\.[a-z0-9_]+")) bad.add(d.id + ": id");
            if (!ids.add(d.id)) bad.add(d.id + ": id twice");
            if (!titles.add(d.cat + "/" + d.title)) bad.add(d.id + ": title twice on its page");
            if (!cats.contains(d.cat) && !"rail".equals(d.cat)) bad.add(d.id + ": no page " + d.cat);
            if (d.title.trim().isEmpty()) bad.add(d.id + ": no title");
            if ((d.parent == null) != (d.needs == null)) bad.add(d.id + ": parent and needs go together");
            if (d.parent != null && (d.parent.equals(d.id) || byId(d.parent) == null)) bad.add(d.id + ": parent");
            if (d.only != null && !d.only.equals("shield") && !d.only.equals("xgimi")) bad.add(d.id + ": only");
            for (String text : new String[] {d.title, d.help, d.words, d.tag, d.needs}) {
                if (text != null && LOOKS_SECRET.matcher(text).find()) bad.add(d.id + ": looks like a link or a key");
            }
        }
        return bad;
    }

    /**
     * Settings' focus that waits for the next frame: one at a time. A newer one, or a cancel (Back, another page,
     * Settings closing), makes the waiting one do nothing when its turn comes, even if it couldn't be taken off the
     * queue (1.6.0-beta.3). Plain Java, for the host checks.
     */
    static final class FocusLater {
        private Runnable armed;

        /** {@code r}, to post: it runs once, and only if nothing newer was armed and it wasn't cancelled. */
        Runnable arm(final Runnable r) {
            final Runnable[] self = new Runnable[1];
            self[0] = () -> {
                if (armed != self[0]) return;
                armed = null;
                r.run();
            };
            armed = self[0];
            return self[0];
        }

        /** Cancels the waiting one; returns it (to take it off the queue), or null when none waits. */
        Runnable cancel() {
            Runnable a = armed;
            armed = null;
            return a;
        }

        boolean waiting() {
            return armed != null;
        }
    }
}
