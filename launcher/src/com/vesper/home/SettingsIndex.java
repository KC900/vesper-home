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
 *
 * <p>1.7.0: a setting's texts come from strings.xml, by id, in the TV's language; Search matches each word against
 * that language and English.
 */
final class SettingsIndex {
    private SettingsIndex() {}

    /** One setting. {@code id} never changes once shipped; the title and help may. */
    static final class Def {
        final String id, cat;
        /** The row that has to be on first for this one to show (another Def's id). */
        final String parent;
        /** Only on some devices: "shield", "xgimi", or "hdmi" (a TV with HDMI inputs); null for all. */
        final String only;
        /**
         * Its texts in strings.xml (1.7.0): the title, help line, other words people search with, and what to tell
         * you when {@code parent} is off; 0 for none. The tags are the texts the row is found by on screen, one id per
         * alternative (the title's own when the row shows its title; none: the page's first row or the theme in use).
         */
        final int titleId, helpId, wordsId, needsId;
        private final int[] tagIds;
        /** The English of a setting whose text hasn't moved into strings.xml yet ("|" between tag alternatives). */
        private final String title0, tag0, help0, words0, needs0;

        Def(String id, String cat, String title, String tag, String help, String words, String parent, String needs, String only) {
            this.id = id;
            this.cat = cat;
            this.title0 = title;
            this.tag0 = tag;
            this.help0 = help;
            this.words0 = words == null ? "" : words;
            this.parent = parent;
            this.needs0 = needs;
            this.only = only;
            this.titleId = this.helpId = this.wordsId = this.needsId = 0;
            this.tagIds = null;
        }

        /** A setting whose texts are in strings.xml: {@code tags} empty for the page's first row. */
        Def(String id, String cat, int title, int[] tags, int help, int words, String parent, int needs, String only) {
            this.id = id;
            this.cat = cat;
            this.titleId = title;
            this.tagIds = tags.clone();
            this.helpId = help;
            this.wordsId = words;
            this.parent = parent;
            this.needsId = needs;
            this.only = only;
            this.title0 = this.tag0 = this.help0 = this.words0 = this.needs0 = null;
        }

        boolean moved() {
            return titleId != 0;
        }

        /** The title, in the TV's language. */
        String title() {
            return moved() ? Tr.t(titleId) : title0;
        }

        /** The help line, or null when the row has none. */
        String help() {
            return moved() ? (helpId == 0 ? null : Tr.t(helpId)) : help0;
        }

        /** The other words people search with ("" for none). */
        String words() {
            return moved() ? (wordsId == 0 ? "" : Tr.t(wordsId)) : words0;
        }

        /** What to tell you while {@code parent} is off, or null. */
        String needs() {
            return moved() ? (needsId == 0 ? null : Tr.t(needsId)) : needs0;
        }

        /** The texts the row is found by on screen, each alternative in turn, in the TV's language. */
        List<String> tags() {
            List<String> out = new ArrayList<>();
            if (moved()) {
                for (int t : tagIds) out.add(Tr.t(t));
            } else if (tag0 != null) {
                out.addAll(Arrays.asList(tag0.split("\\|")));
            }
            return out;
        }

        /** The first of {@link #tags()}, or null: what a row that isn't built by the usual row pieces is tagged with. */
        String tag() {
            List<String> t = tags();
            return t.isEmpty() ? null : t.get(0);
        }

        /** What Search settings shows under the title: the page, then the help line. */
        String detail(String catLabel) {
            String h = help();
            return h == null || h.isEmpty() ? catLabel : catLabel + "  \u00b7  " + h;
        }

        /** What Search compares a query with: the TV's language, and English when that's another. */
        List<Forms> forms() {
            Forms local = new Forms(title(), words(), help());
            if (!moved()) return Collections.singletonList(local);
            Forms en = new Forms(Tr.en(titleId), wordsId == 0 ? "" : Tr.en(wordsId), helpId == 0 ? null : Tr.en(helpId));
            return en.titleNorm.equals(local.titleNorm) && en.other.equals(local.other) && en.helpNorm.equals(local.helpNorm)
                    ? Collections.singletonList(local) : Arrays.asList(local, en);
        }
    }

    /** One language's words of a setting, normalized for Search. */
    static final class Forms {
        final String titleNorm, other, helpNorm;
        final String[] titleWords, otherWords, helpWords;

        Forms(String title, String words, String help) {
            titleNorm = norm(title);
            other = norm(words);
            helpNorm = norm(help);
            titleWords = split(titleNorm);
            otherWords = split(other);
            helpWords = split(helpNorm);
        }
    }

    private static final List<Def> DEFS = new ArrayList<>();

    /** A setting whose texts are in strings.xml, found on screen by its title (0: no help line, or no other words). */
    private static Def def(String id, String cat, int title, int help, int words) {
        return add(new Def(id, cat, title, new int[] {title}, help, words, null, 0, null));
    }

    /** A setting that shapes Vesper's picks: shown while the spotlight's Titles from is set to those (1.8.0). */
    private static Def picks(String id, int title, int help, int words) {
        return add(new Def(id, "spotlight", title, new int[] {title}, help, words, "spotlight.source", R.string.set_needs_spotlight_source, null));
    }

    private static Def add(Def d) {
        DEFS.add(d);
        return d;
    }

    // ---- Look & feel (1.8.0: visual look, backdrop, icons and motion together)
    static final Def THEME = add(new Def("look.theme", "look", R.string.set_look_theme, new int[] {},
            R.string.set_look_theme_help, R.string.set_look_theme_words, null, 0, null));
    static final Def FINISH = add(new Def("look.finish", "look", R.string.set_look_finish, new int[] {R.string.set_look_finish_tag},
            R.string.set_look_finish_help, R.string.set_look_finish_words, null, 0, null));
    static final Def ATMOSPHERE = add(new Def("look.atmosphere", "look", R.string.set_look_atmosphere, new int[] {R.string.set_look_atmosphere_tag},
            R.string.set_look_atmosphere_help, R.string.set_look_atmosphere_words, null, 0, null));
    static final Def BACKDROP = def("look.backdrop", "look", R.string.set_look_backdrop,
            R.string.set_look_backdrop_help, R.string.set_look_backdrop_words);
    static final Def WALLPAPERS = add(new Def("look.wallpapers", "look", R.string.set_look_wallpapers,
            new int[] {R.string.set_look_wallpapers},
            R.string.set_look_wallpapers_help, R.string.set_look_wallpapers_words, "look.backdrop", R.string.set_needs_look_backdrop, null));
    static final Def ART_COLOURS = def("layout.art_colours", "look", R.string.set_layout_art_colours,
            R.string.set_layout_art_colours_help, R.string.set_layout_art_colours_words);
    static final Def EVENING = def("layout.evening", "look", R.string.set_layout_evening,
            R.string.set_layout_evening_help, R.string.set_layout_evening_words);
    static final Def BRIGHT = def("layout.bright", "look", R.string.set_layout_bright,
            R.string.set_layout_bright_help, R.string.set_layout_bright_words);
    static final Def ICON_PACK = def("sources.icon_pack", "look", R.string.set_sources_icon_pack,
            R.string.set_sources_icon_pack_help, R.string.set_sources_icon_pack_words);
    static final Def REDUCED_MOTION = def("look.reduced_motion", "look", R.string.set_look_reduced_motion,
            R.string.set_look_reduced_motion_help, R.string.set_look_reduced_motion_words);
    static final Def INTRO = def("layout.intro", "look", R.string.set_layout_intro,
            R.string.set_layout_intro_help, R.string.set_layout_intro_words);

    // ---- Home & ambient (dock, size, clock, weather and all four Ambient & screensaver settings)
    static final Def DOCK = def("layout.dock", "layout", R.string.set_layout_dock, R.string.set_layout_dock_help, R.string.set_layout_dock_words);
    /** Only with the Cinema Dock (1.8.2): off, Down shows all the shelves together, as in 1.7.2. */
    static final Def ONE_SHELF = add(new Def("layout.one_shelf", "layout", R.string.set_layout_one_shelf, new int[] {R.string.set_layout_one_shelf},
            R.string.set_layout_one_shelf_help, R.string.set_layout_one_shelf_words, "layout.dock", R.string.set_needs_layout_dock_on, null));
    /** Only with one shelf at a time (1.9.2), off until chosen. */
    static final Def LIST_SHELVES = add(new Def("layout.list_shelves", "layout", R.string.set_layout_list_shelves, new int[] {R.string.set_layout_list_shelves},
            R.string.set_layout_list_shelves_help, R.string.set_layout_list_shelves_words, "layout.one_shelf", R.string.set_needs_layout_one_shelf, null));
    /** The streaming services' shelf (1.9.2, GitHub #21): in both layouts. */
    static final Def SERVICES = def("layout.services", "layout", R.string.set_layout_services, R.string.set_layout_services_help, R.string.set_layout_services_words);
    /** Only with the Cinema Dock (1.9.2): Square, as it always was, Round, Wide or Pill. */
    static final Def DOCK_SHAPE = add(new Def("layout.dock_shape", "layout", R.string.set_layout_dock_shape, new int[] {R.string.set_layout_dock_shape},
            R.string.set_layout_dock_shape_help, R.string.set_layout_dock_shape_words, "layout.dock", R.string.set_needs_layout_dock_on, null));
    static final Def APPS_FIRST = add(new Def("layout.apps_first", "layout", R.string.set_layout_apps_first, new int[] {R.string.set_layout_apps_first},
            R.string.set_layout_apps_first_help, R.string.set_layout_apps_first_words, "layout.dock", R.string.set_needs_layout_dock, null));
    static final Def UI_SIZE = def("layout.ui_size", "layout", R.string.set_layout_ui_size,
            R.string.set_layout_ui_size_help, R.string.set_layout_ui_size_words);
    static final Def POSTER_LABELS = def("layout.poster_labels", "layout", R.string.set_layout_poster_labels,
            R.string.set_layout_poster_labels_help, R.string.set_layout_poster_labels_words);
    static final Def EDGE = def("layout.edge", "layout", R.string.set_layout_edge, 0, R.string.set_layout_edge_words);
    static final Def HDMI = add(new Def("layout.hdmi", "layout", R.string.set_layout_hdmi, new int[] {R.string.set_layout_hdmi},
            R.string.set_layout_hdmi_help, R.string.set_layout_hdmi_words, null, 0, "hdmi"));
    static final Def CLOCK_24H = def("layout.clock_24h", "layout", R.string.set_layout_clock_24h,
            R.string.set_layout_clock_24h_help, R.string.set_layout_clock_24h_words);
    /** 1.9.1: the date in the pill at the top left, off until chosen. */
    static final Def CLOCK_DATE = def("layout.clock_date", "layout", R.string.set_layout_clock_date,
            R.string.set_layout_clock_date_help, R.string.set_layout_clock_date_words);
    static final Def WEATHER = def("layout.weather", "layout", R.string.set_layout_weather,
            R.string.set_layout_weather_help, R.string.set_layout_weather_words);
    static final Def TEMP_UNIT = add(new Def("layout.temp_unit", "layout", R.string.set_layout_temp_unit, new int[] {R.string.set_layout_temp_unit},
            R.string.set_layout_temp_unit_help, R.string.set_layout_temp_unit_words, "layout.weather", R.string.set_needs_layout_weather, null));
    static final Def WEATHER_PLACE = add(new Def("layout.weather_place", "layout", R.string.set_layout_weather_place,
            new int[] {R.string.set_layout_weather_place},
            R.string.set_layout_weather_place_help, R.string.set_layout_weather_place_words, "layout.weather", R.string.set_needs_layout_weather, null));
    /** 1.9.0 (asked on Reddit): the song that's playing, at the top of Home and in Ambient; needs notification access. */
    static final Def NOW_PLAYING = def("layout.now_playing", "layout", R.string.set_layout_now_playing,
            R.string.set_layout_now_playing_help, R.string.set_layout_now_playing_words);
    static final Def AMBIENT = def("device.ambient", "layout", R.string.set_device_ambient,
            R.string.set_device_ambient_help, R.string.set_device_ambient_words);
    static final Def SCREENSAVER = def("device.screensaver", "layout", R.string.screensaver_title,
            R.string.set_device_screensaver_help, R.string.set_device_screensaver_words);
    static final Def AMBIENT_ART = add(new Def("layout.ambient_art", "layout", R.string.set_layout_ambient_art, new int[] {R.string.set_layout_ambient_art},
            R.string.set_layout_ambient_art_help, R.string.set_layout_ambient_art_words, "device.ambient", R.string.set_needs_device_ambient, null));
    static final Def AMBIENT_CLOCK = add(new Def("layout.ambient_clock", "layout", R.string.set_layout_ambient_clock,
            new int[] {R.string.set_layout_ambient_clock},
            R.string.set_layout_ambient_clock_help, R.string.set_layout_ambient_clock_words, "device.ambient", R.string.set_needs_device_ambient, null));

    // ---- Spotlight & feeds (Spotlight, For you, language & region side by side, add-ons and Watchlist lists)
    static final Def SPOT_SOURCE = def("spotlight.source", "spotlight", R.string.set_spotlight_source,
            R.string.set_spotlight_source_help, R.string.set_spotlight_source_words);
    /** The four that shape Vesper's picks; a list of your own shows as it is. */
    static final Def SPOT_TYPE = picks("spotlight.type", R.string.set_spotlight_type,
            R.string.set_spotlight_type_help, R.string.set_spotlight_type_words);
    static final Def SPOT_RATING = picks("spotlight.rating", R.string.set_spotlight_rating,
            R.string.set_spotlight_rating_help, R.string.set_spotlight_rating_words);
    static final Def SPOT_SPEED = def("spotlight.speed", "spotlight", R.string.set_spotlight_speed,
            R.string.set_spotlight_speed_help, R.string.set_spotlight_speed_words);
    static final Def SPOT_REFRESH = picks("spotlight.refresh", R.string.set_spotlight_refresh,
            R.string.set_spotlight_refresh_help, R.string.set_spotlight_refresh_words);
    static final Def MIX_FY = picks("spotlight.mix_fy", R.string.set_spotlight_mix_fy,
            R.string.set_spotlight_mix_fy_help, R.string.set_spotlight_mix_fy_words);
    static final Def FOR_YOU = def("spotlight.for_you", "spotlight", R.string.set_spotlight_for_you,
            R.string.set_spotlight_for_you_help, R.string.set_spotlight_for_you_words);
    static final Def LANGUAGE = def("spotlight.language", "spotlight", R.string.set_spotlight_language,
            R.string.set_spotlight_language_help, R.string.set_spotlight_language_words);
    static final Def REGION = def("layout.region", "spotlight", R.string.set_layout_region,
            R.string.set_layout_region_help, R.string.set_layout_region_words);
    static final Def REGION2 = def("layout.region2", "spotlight", R.string.set_layout_region2,
            R.string.set_layout_region2_help, R.string.set_layout_region2_words);
    static final Def ADDONS = def("sources.addons", "spotlight", R.string.set_sources_addons,
            R.string.set_sources_addons_help, R.string.set_sources_addons_words);
    static final Def SHELF_LISTS = def("spotlight.shelf_lists", "spotlight", R.string.set_spotlight_shelf_lists,
            R.string.set_spotlight_shelf_lists_help, R.string.set_spotlight_shelf_lists_words);

    // ---- Apps & Live TV (player, Continue watching, Live TV and one collapsed Hidden items row)
    static final Def PLAYER = def("sources.player", "sources", R.string.set_sources_player,
            R.string.set_sources_player_help, R.string.set_sources_player_words);
    static final Def FILL = def("sources.fill", "sources", R.string.set_sources_fill,
            R.string.set_sources_fill_help, R.string.set_sources_fill_words);
    static final Def FILL_APPS = add(new Def("sources.fill_apps", "sources", R.string.set_sources_fill_apps,
            new int[] {R.string.set_sources_fill_apps},
            R.string.set_sources_fill_apps_help, R.string.set_sources_fill_apps_words, "sources.fill", R.string.set_needs_sources_fill, null));
    static final Def OPENED = def("sources.opened", "sources", R.string.hm_opened,
            R.string.set_sources_opened_help, R.string.set_sources_opened_words);
    static final Def CW_ACCESS = def("sources.cw_access", "sources", R.string.set_sources_cw_access,
            R.string.set_sources_cw_access_help, R.string.set_sources_cw_access_words);
    static final Def LIVE_HOME = def("livetv.home", "sources", R.string.set_livetv_home,
            R.string.set_livetv_home_help, R.string.set_livetv_home_words);
    static final Def LIVE_OPENS = add(new Def("livetv.opens", "sources", R.string.set_livetv_opens,
            new int[] {R.string.set_livetv_opens},
            R.string.set_livetv_opens_help, R.string.set_livetv_opens_words, "livetv.home", R.string.set_needs_livetv_home, null));
    static final Def GUIDE = def("livetv.guide", "sources", R.string.set_livetv_guide,
            R.string.set_livetv_guide_help, R.string.set_livetv_guide_words);
    static final Def PLAYLIST = add(new Def("livetv.playlist", "sources", R.string.set_livetv_playlist,
            new int[] {R.string.set_livetv_playlist},
            R.string.set_livetv_playlist_help, R.string.set_livetv_playlist_words, "livetv.opens", R.string.set_needs_livetv_opens, null));
    static final Def NUVIO_LIVE = add(new Def("livetv.nuvio", "sources", R.string.set_livetv_nuvio,
            new int[] {R.string.set_livetv_nuvio},
            R.string.set_livetv_nuvio_help, R.string.set_livetv_nuvio_words, "livetv.opens", R.string.set_needs_livetv_opens, null));
    static final Def HIDDEN_ITEMS = def("sources.hidden_items", "sources", R.string.set_sources_hidden_items,
            R.string.set_sources_hidden_items_help, R.string.set_sources_hidden_items_words);

    // ---- Device & remote (launcher, remote, storage and TV tweaks)
    static final Def HOME_SCREEN = def("device.home_screen", "device", R.string.set_device_home_screen,
            R.string.set_device_home_screen_help, R.string.set_device_home_screen_words);
    static final Def REMOTE = def("device.remote", "device", R.string.remote_title,
            R.string.set_device_remote_help, R.string.set_device_remote_words);
    static final Def CACHES = def("device.caches", "device", R.string.set_device_caches,
            R.string.set_device_caches_help, R.string.set_device_caches_words);
    static final Def BIGGEST = def("device.biggest", "device", R.string.set_device_biggest,
            R.string.set_device_biggest_help, R.string.set_device_biggest_words);
    static final Def BEDTIME = def("device.bedtime", "device", R.string.set_device_bedtime,
            R.string.set_device_bedtime_help, R.string.set_device_bedtime_words);
    static final Def DNS = def("device.dns", "device", R.string.set_device_dns, 0, R.string.set_device_dns_words);
    static final Def POWER = add(new Def("device.power", "device", R.string.set_device_power, new int[] {R.string.set_device_power},
            0, R.string.set_device_power_words, null, 0, "xgimi"));
    static final Def ANIMATION = def("device.animation", "device", R.string.set_device_animation, 0, R.string.set_device_animation_words);
    static final Def TV_RECS = def("device.tv_recs", "device", R.string.set_device_tv_recs, 0, R.string.set_device_tv_recs_words);
    static final Def NETWORK = def("device.network", "device", R.string.set_device_network,
            R.string.set_device_network_help, R.string.set_device_network_words);
    static final Def UNINSTALL = def("device.uninstall", "device", R.string.set_device_uninstall,
            R.string.set_device_uninstall_help, R.string.set_device_uninstall_words);

    // ---- Backup & updates (single home for Phone setup QR, TMDB key, Setup checklist and updates)
    static final Def BACKUP_CARD = def("backup.phone", "backup", R.string.set_backup_phone,
            R.string.set_backup_phone_help, R.string.set_backup_phone_words);
    static final Def TMDB_KEY = def("sources.tmdb_key", "backup", R.string.set_sources_tmdb_key,
            R.string.set_sources_tmdb_key_help, R.string.set_sources_tmdb_key_words);
    static final Def CHECKLIST = def("sources.checklist", "backup", R.string.set_sources_checklist,
            R.string.set_sources_checklist_help, R.string.set_sources_checklist_words);
    static final Def AUTO_UPDATE = def("backup.auto_update", "backup", R.string.set_backup_auto_update,
            R.string.set_backup_auto_update_help, R.string.set_backup_auto_update_words);
    static final Def WHATS_NEW = def("backup.whats_new", "backup", R.string.set_backup_whats_new,
            R.string.set_backup_whats_new_help, R.string.set_backup_whats_new_words);
    static final Def ABOUT = def("backup.about", "backup", R.string.set_backup_about, 0, R.string.set_backup_about_words);

    // ---- Profiles (opened from the Profile card at the top of the rail)
    static final Def ADD_PROFILE = add(new Def("profiles.add", "profiles", R.string.set_profiles_add, new int[] {R.string.set_profiles_add_tag},
            R.string.set_profiles_add_help, R.string.set_profiles_add_words, null, 0, null));
    static final Def PROFILE_WAKE = add(new Def("profiles.wake", "profiles", R.string.set_profiles_wake, new int[] {R.string.set_profiles_wake},
            R.string.set_profiles_wake_help, R.string.set_profiles_wake_words, "profiles.add", R.string.set_needs_profiles_add, null));

    // ---- the rail's footer (pinned at the bottom of the left column)
    static final Def SYSTEM = add(new Def("device.system", "rail", R.string.set_device_system,
            new int[] {R.string.set_device_system_shield, R.string.set_device_system_projector, R.string.set_device_system},
            R.string.set_device_system_help, R.string.set_device_system_words, null, 0, null));
    static final Def SLEEP = def("rail.sleep", "rail", R.string.set_rail_sleep, R.string.set_rail_sleep_help, R.string.set_rail_sleep_words);

    /** The settings, in Settings' own order. */
    static List<Def> defs() {
        return Collections.unmodifiableList(DEFS);
    }

    static Def byId(String id) {
        for (Def d : DEFS) if (d.id.equals(id)) return d;
        return null;
    }

    /** A category of the rail as a result of its own: Search settings shows it after the settings it holds. */
    static Def page(String catId, int label, int subtitle) {
        return new Def("page." + catId, catId, label, new int[] {}, subtitle, 0, null, 0, null);
    }

    // ------------------------------------------------------------------ search

    /**
     * Words that only carry the question ("how do I change the clock"): left out unless nothing else is left. The
     * English ones and the TV's language's (a translated text, so a Dutch "de klok" still finds the clock).
     */
    private static Set<String> filler() {
        Set<String> out = new HashSet<>(Arrays.asList(split(norm(Tr.en(R.string.settings_search_filler)))));
        out.addAll(Arrays.asList(split(norm(Tr.t(R.string.settings_search_filler)))));
        return out;
    }

    /**
     * Lower case, accents and punctuation gone, single spaces: "Wi-Fi & Ethernet" -> "wi fi ethernet". The letters
     * NFD doesn't take apart become their plain look-alikes first (Polish "wyłącz" -> "wylacz", German "Größe" ->
     * "grosse"), or they would vanish with the punctuation.
     */
    static String norm(String s) {
        if (s == null) return "";
        String t = s.replace("\u0142", "l").replace("\u0141", "L").replace("\u00df", "ss").replace("\u1e9e", "SS")
                .replace("\u00f8", "o").replace("\u00d8", "O").replace("\u00e6", "ae").replace("\u00c6", "AE")
                .replace("\u0153", "oe").replace("\u0152", "OE").replace("\u0111", "d").replace("\u0110", "D");
        t = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        t = t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
        return t;
    }

    private static String[] split(String normed) {
        return normed.isEmpty() ? new String[0] : normed.split(" ");
    }

    /** The words of a query that count: fillers left out, unless they're all there is. */
    static List<String> tokens(String query) {
        String[] all = split(norm(query));
        Set<String> filler = filler();
        List<String> out = new ArrayList<>();
        for (String w : all) if (!filler.contains(w)) out.add(w);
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

    /**
     * How well one word of the query fits, in whichever language fits it best; 0 when it doesn't fit at all (then
     * the setting isn't a result).
     */
    private static int tokenScore(List<Forms> langs, String token) {
        String[] forms = token.length() > 4 && token.endsWith("s")
                ? new String[] {token, token.substring(0, token.length() - 1)} : new String[] {token};
        int best = 0;
        for (Forms d : langs) {
            for (String t : forms) {
                if (equal(d.titleWords, t)) best = Math.max(best, 7);
                else if (starts(d.titleWords, t)) best = Math.max(best, 6);
                else if (starts(d.otherWords, t)) best = Math.max(best, 4);
                else if (starts(d.helpWords, t)) best = Math.max(best, 2);
                else if (t.length() >= 4 && (d.titleNorm.contains(t) || d.other.contains(t))) best = Math.max(best, 1);
            }
        }
        return best;
    }

    /** How well the whole query fits {@code d}, 0 when one of its words doesn't fit; the TV's settings row is also found by the name this device shows. */
    static int score(Def d, String query, String device) {
        return score(forms(d, device), query);
    }

    private static int score(List<Forms> langs, String query) {
        List<String> tokens = tokens(query);
        if (tokens.isEmpty()) return 0;
        int total = 0;
        for (String t : tokens) {
            int s = tokenScore(langs, t);
            if (s == 0) return 0;
            total += s;
        }
        String q = norm(query);
        int title = 0;
        for (Forms f : langs) {
            if (f.titleNorm.equals(q)) title = Math.max(title, 7);
            else if (q.length() >= 2 && f.titleNorm.startsWith(q)) title = Math.max(title, 5);
            else if (q.length() >= 3 && f.titleNorm.contains(q)) title = Math.max(title, 3);
        }
        return total + title;
    }

    /**
     * The best {@code max} results for {@code query} among {@code all}, best first; equal ones keep their order.
     * {@code device} names what this TV is and has, by spaces: "shield", "xgimi", "hdmi" (HDMI inputs), or "" (a
     * setting only some devices have is left out elsewhere).
     */
    static List<Def> find(List<Def> all, String query, String device, int max) {
        List<int[]> scored = new ArrayList<>(); // {score, index}
        for (int i = 0; i < all.size(); i++) {
            Def d = all.get(i);
            if (d.only != null && !(" " + device + " ").contains(" " + d.only + " ")) continue;
            int s = score(d, query, device);
            if (s > 0) scored.add(new int[] {s, i});
        }
        Collections.sort(scored, (a, b) -> a[0] != b[0] ? Integer.compare(b[0], a[0]) : Integer.compare(a[1], b[1]));
        List<Def> out = new ArrayList<>();
        for (int i = 0; i < scored.size() && out.size() < max; i++) out.add(all.get(scored.get(i)[1]));
        return out;
    }

    /** The tag to look for on screen for {@code d}: each alternative in turn. */
    static List<String> tags(Def d) {
        return d.tags();
    }

    /** Which of {@link #SYSTEM}'s names a device shows (its tags): a projector's, a Shield's, or the plain one. */
    static int systemTag(String device) {
        String dev = " " + device + " ";
        return dev.contains(" xgimi ") ? 1 : dev.contains(" shield ") ? 0 : 2;
    }

    /**
     * The name {@code d} has on this device's screen: the TV's own settings are named as the device names them
     * ("Shield settings"), everything else by its title. Search settings shows this (1.7.0: it said "System settings"
     * on a Shield, beside a rail row saying "Shield settings").
     */
    static String shownTitle(Def d, String device) {
        return d == SYSTEM ? d.tags().get(systemTag(device)) : d.title();
    }

    /**
     * {@link Def#forms()}, plus, for the TV's settings row, the name this device shows and "TV settings" (what people
     * type for them, and "TV" alone is in many titles), each with its English.
     */
    static List<Forms> forms(Def d, String device) {
        if (d != SYSTEM || !d.moved()) return d.forms();
        List<Forms> out = new ArrayList<>(d.forms());
        for (int name : new int[] {d.tagIds[systemTag(device)], R.string.set_device_system_tv}) {
            out.add(new Forms(Tr.t(name), d.words(), d.help()));
            String en = Tr.en(name);
            if (!norm(en).equals(norm(Tr.t(name)))) {
                out.add(new Forms(en, d.wordsId == 0 ? "" : Tr.en(d.wordsId), d.helpId == 0 ? null : Tr.en(d.helpId)));
            }
        }
        return out;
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
            if (!titles.add(d.cat + "/" + d.title())) bad.add(d.id + ": title twice on its page");
            if (!cats.contains(d.cat) && !"rail".equals(d.cat) && !"profiles".equals(d.cat)) bad.add(d.id + ": no page " + d.cat);
            if (d.title() == null || d.title().trim().isEmpty()) bad.add(d.id + ": no title");
            if (d.moved() && d.tags().size() != d.tagIds.length) bad.add(d.id + ": tags");
            if ((d.parent == null) != (d.needs() == null)) bad.add(d.id + ": parent and needs go together");
            if (d.parent != null && (d.parent.equals(d.id) || byId(d.parent) == null)) bad.add(d.id + ": parent");
            if (d.only != null && !d.only.matches("shield|xgimi|hdmi")) bad.add(d.id + ": only");
            List<String> texts = new ArrayList<>(Arrays.asList(d.title(), d.help(), d.words(), d.needs()));
            texts.addAll(d.tags());
            for (String text : texts) {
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
