package com.vesper.home;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The 22 streaming-service folders from the user's Nuvio Personalized setup (same order, same tile
 * art, title logos and backdrops). Titles come from TMDB (same lists and provider filters Nuvio uses)
 * when a TMDB key is set, otherwise from the public Streaming Catalogs addon.
 */
final class Streaming {
    private static final String TAG = "VesperStreaming";
    static final String CATALOG = "https://7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club";
    private static final String K = "https://imkaptain.github.io/nuvio-assets/assets/images/";
    private static final String P = "https://raw.githubusercontent.com/bramst0ne/prism-wallpapers/main/collections/";
    private static final String A = "https://raw.githubusercontent.com/ImKaptain/nuvio-art/main/art/streaming-services/";
    private static final String Q = "https://raw.githubusercontent.com/ImKaptain/nuvio-assets/main/collections/";
    private static final String BD = "/backdrops/t2_flat_1080p.jpg";

    static final class Service {
        final String key, name, catalog, cover, logo, hero, providers, region;
        final long tmdbList;
        final int color;
        Service(String key, String name, String catalog, int color, String cover, String logo, String hero,
                String providers, String region, long tmdbList) {
            this.key = key; this.name = name; this.catalog = catalog; this.color = color;
            this.cover = cover; this.logo = logo; this.hero = hero;
            this.providers = providers; this.region = region; this.tmdbList = tmdbList;
        }
        boolean hasCatalog() { return catalog != null; }
    }

    static final class Row {
        final String title;
        final List<Nuvio.Item> items;
        /**
         * Only where TMDB has more of it (See all, 1.9.2): which row this is, and the address that filled it. The address
         * holds the TMDB key, so it stays in memory: an Intent gets the id, and the row is found again by it.
         */
        final String id, from;
        Row(String title, List<Nuvio.Item> items) { this(title, items, null, null); }
        Row(String title, List<Nuvio.Item> items, String id, String from) {
            this.title = title; this.items = items; this.id = id; this.from = from;
        }
    }

    static final Service[] ALL = {
            new Service("netflix", "Netflix", "nfx", 0xFFE50914, K + "49571953.webp", P + "networks/213-netflix/logos/color/213_color_1.png", P + "networks/213-netflix" + BD, "8|1796", "US", 8679739),
            new Service("appletv", "Apple TV+", "atp", 0xFF9A9AA2, K + "4d8f0a8f.webp", P + "networks/2552-apple-tv/logos/color/2552_color_1.png", P + "networks/2552-apple-tv" + BD, "350", "US", 8679741),
            new Service("hulu", "Hulu", "hlu", 0xFF1CE783, K + "3a4d1b46.webp", P + "networks/453-hulu/logos/color/453_color_1.png", P + "providers/15-hulu" + BD, "15", "US", 8679743),
            new Service("prime", "Prime Video", "amp", 0xFF1A98FF, K + "5c86c888.webp", K + "f9b1d40a.webp", P + "providers/9-amazon-prime-video" + BD, "9|119|2100", "US", 8679742),
            new Service("amc", "AMC+", null, 0xFF16B3A6, A + "amcplus/amcplus-cover.png", Q + "providers/526-amc/logos/color/4661_amc_1.png", Q + "providers/526-amc" + BD, "526", "US", 8679755),
            new Service("crave", "Crave", null, 0xFF1E8CFF, A + "crave/crave-cover.png", null, A + "crave/crave-backdrop.jpg", "230", "CA", 0),
            new Service("criterion", "Criterion Channel", "crc", 0xFF8A8A8A, A + "criterion-channel/criterion-channel-cover.png", P + "providers/258-criterion-channel/logos/white/258_white_1.png", P + "providers/258-criterion-channel" + BD, "258", "US", 0),
            new Service("crunchyroll", "Crunchyroll", "cru", 0xFFF47521, K + "129a4038.webp", "https://upload.wikimedia.org/wikipedia/commons/thumb/d/de/Crunchyroll_logo_2024.png/960px-Crunchyroll_logo_2024.png", P + "providers/283-crunchyroll" + BD, "283", "US", 8679744),
            new Service("curiosity", "Curiosity Stream", "cts", 0xFFF2B33D, A + "curiosity-stream/curiosity-stream-cover.png", "https://upload.wikimedia.org/wikipedia/commons/thumb/3/37/CuriosityStream.svg/960px-CuriosityStream.svg.png", K + "dce3256c.webp", "190", "US", 0),
            new Service("discovery", "Discovery+", "dpe", 0xFF2175D9, K + "dbed63f2.webp", K + "4676e4ff.webp", K + "8815e841.webp", "520|524", "US", 8679745),
            // 2336 is JioHotstar, how Disney+ streams in India; 122 is TMDB's other "Disney+" entry. An id with no offers in a region changes nothing there.
            new Service("disney", "Disney+", "dnp", 0xFF1A3DBE, K + "b8c0d25b.webp", P + "networks/2739-disney/logos/color/2739_color_4.png", P + "providers/337-disney-plus" + BD, "337|122|2336", "US", 8679746),
            new Service("hayu", "Hayu", "hay", 0xFFFF2D6F, A + "hayu/hayu-cover.png", null, A + "hayu/hayu-backdrop.jpg", "223", "CA", 0),
            new Service("max", "HBO Max", "hbm", 0xFF2B3DF5, K + "b59babf1.webp", K + "6e4c10d3.webp", P + "providers/1899-hbo-max" + BD, "1899|1825|384", "US", 8679740),
            new Service("magellan", "MagellanTV", "mgl", 0xFF35C2E8, A + "magellan/magellan-cover.png", null, A + "magellan/magellan-backdrop.jpg", "551", "US", 0),
            new Service("mgm", "MGM+", null, 0xFFC8A55A, K + "d490e713.webp", P + "networks/6219-mgm/logos/color/6219_color_1.png", P + "providers/34-mgm-plus" + BD, "34|588|2141", "US", 8679747),
            new Service("mubi", "MUBI", "mbi", 0xFF1032D8, K + "7c4bd708.webp", P + "companies/204957-mubi/logos/white/204957_white_2.png", P + "companies/204957-mubi" + BD, "11", "US", 8679748),
            new Service("paramount", "Paramount+", "pmp", 0xFF0064FF, A + "paramount-plus/paramount-plus-cover.png", P + "networks/4330-paramount/logos/color/4330_color_2.png", P + "providers/2303-paramount-plus-premium" + BD, "531|2303|1853", "US", 8679749),
            new Service("peacock", "Peacock", "pcp", 0xFFE8E8E8, K + "970b675f.webp", P + "networks/3353-peacock/logos/color/3353_color_1.png", P + "providers/386-peacock-premium" + BD, "387", "US", 8679750),
            new Service("pluto", "Pluto TV", null, 0xFFFF3EA5, A + "pluto-tv/pluto-tv-cover.png", "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c3/Pluto_TV_logo_2024.svg/500px-Pluto_TV_logo_2024.svg.png", Q + "providers/300-pluto-tv" + BD, "300", "US", 8679754),
            new Service("shudder", "Shudder", "shd", 0xFFE01C1C, K + "99e24ce1.webp", P + "companies/142877-shudder/logos/color/142877_color_1.png", P + "providers/99-shudder" + BD, "99", "US", 8679751),
            new Service("starz", "Starz", "stz", 0xFF8BE04F, K + "9e92f9b6.webp", K + "262762fd.webp", P + "providers/43-starz" + BD, "43|318", "US", 8679752),
            new Service("tubi", "Tubi", null, 0xFF7A00F5, A + "tubi/tubi-cover.png", Q + "companies/153734-tubi/logos/color/153734_color_1.png", Q + "companies/153734-tubi" + BD, "73", "US", 8679753),
    };

    private static final Object MEM_LOCK = new Object();
    private static final Map<String, List<Row>> mem = new HashMap<>();
    private static final Map<String, Long> memAt = new HashMap<>();
    /** The language a service's row titles were made in: a hit in another is made again (Codex's last 1.7.0 review, F2). */
    private static final Map<String, String> memLang = new HashMap<>();
    private static final Map<String, String> memFallbackRegion = new HashMap<>();
    private static int memGen;

    private Streaming() {}

    static Service find(String key) {
        for (Service s : ALL) if (s.key.equals(key)) return s;
        return ALL[0];
    }

    static String tmdbKey(Context c) { return U.prefs(c).getString("tmdb_key", ""); }

    /** Pure TMDB language/region & player deep-link helpers (host-JVM testable without triggering Streaming.<clinit>). */
    static final class LocaleCfg {
        static final String[] LANG_VALUES = {"", "en-US", "fr-FR", "es-ES", "es-MX", "pt-BR", "pt-PT", "nl-NL", "de-DE", "it-IT", "pl-PL",
                "hi-IN", "bn-IN", "ta-IN", "te-IN", "ml-IN", "kn-IN", "mr-IN"};
        /** India's languages read in English first, so the list stays readable on a TV without a font for the script. */
        static final String[] LANG_LABELS = {"Auto", "English", "Fran\u00e7ais", "Espa\u00f1ol (ES)", "Espa\u00f1ol (LATAM)", "Portugu\u00eas (BR)", "Portugu\u00eas (PT)", "Nederlands", "Deutsch", "Italiano", "Polski",
                "Hindi (\u0939\u093f\u0928\u094d\u0926\u0940)", "Bengali (\u09ac\u09be\u0982\u09b2\u09be)",
                "Tamil (\u0ba4\u0bae\u0bbf\u0bb4\u0bcd)", "Telugu (\u0c24\u0c46\u0c32\u0c41\u0c17\u0c41)",
                "Malayalam (\u0d2e\u0d32\u0d2f\u0d3e\u0d33\u0d02)", "Kannada (\u0c95\u0ca8\u0ccd\u0ca8\u0ca1)",
                "Marathi (\u092e\u0930\u093e\u0920\u0940)"};
        /** India's languages on the Content language list (ISO 639-1, as TMDB's original language), and their names. */
        static final String[] INDIA_LANGS = {"hi", "bn", "ta", "te", "ml", "kn", "mr"};
        static final String[] INDIA_LANG_NAMES = {"Hindi", "Bengali", "Tamil", "Telugu", "Malayalam", "Kannada", "Marathi"};
        static final String[] REGION_VALUES = {"", "US", "GB", "CA", "BE", "NL", "FR", "DE", "ES", "PT", "BR", "IT", "PL", "AU", "MX", "JP", "IN"};
        static final String[] REGION_LABELS = {"Auto", "United States", "United Kingdom", "Canada", "Belgium", "Netherlands", "France", "Germany", "Spain", "Portugal", "Brazil", "Italy", "Poland", "Australia", "Mexico", "Japan", "India"};
        private static final String LATAM = "MX,AR,CO,CL,PE,VE,EC,UY,PY,BO,CR,PA,GT,DO,HN,SV,NI,PR";

        private LocaleCfg() {}

        /**
         * Resolves TMDB content language. For Auto, maps languages to their primary TMDB tag (e.g. nl-BE -> nl-NL,
         * de-AT -> de-DE, fr-BE -> fr-FR) because TMDB leaves regional variants empty for many titles; keeps regional
         * variants only for Portuguese (PT vs BR) and Spanish (ES vs LATAM).
         */
        static String resolveLanguage(String pref, String deviceLang, String deviceCountry) {
            if (pref != null) {
                String p = pref.trim();
                if (p.matches("[a-z]{2}-[A-Z]{2}")) return p;
            }
            String l = deviceLang == null ? "" : deviceLang.trim().toLowerCase(java.util.Locale.ROOT);
            if (!l.matches("[a-z]{2}")) return "en-US";
            String c = deviceCountry == null ? "" : deviceCountry.trim().toUpperCase(java.util.Locale.ROOT);
            if ("en".equals(l)) return "en-US";
            if ("nl".equals(l)) return "nl-NL";
            if ("de".equals(l)) return "de-DE";
            if ("fr".equals(l)) return "fr-FR";
            if ("it".equals(l)) return "it-IT";
            if ("pl".equals(l)) return "pl-PL";
            if ("pt".equals(l)) return "PT".equals(c) ? "pt-PT" : "pt-BR";
            if ("es".equals(l)) return (c.length() == 2 && LATAM.contains(c)) ? "es-MX" : "es-ES";
            if (c.matches("[A-Z]{2}")) return l + "-" + c;
            return l + "-" + l.toUpperCase(java.util.Locale.ROOT);
        }

        static String languageDisplayName(String tmdbLang) {
            for (int i = 1; i < LANG_VALUES.length; i++) {
                if (LANG_VALUES[i].equals(tmdbLang)) return languageLabel(i);
            }
            return tmdbLang == null ? "English" : tmdbLang;
        }

        /**
         * A Content language as the list shows it: in its own name ("Fran\u00e7ais"); India's start with their name in
         * the texts' language and then their own ("Tamil (\u0ba4\u0bae\u0bbf\u0bb4\u0bcd)").
         */
        static String languageLabel(int i) {
            String label = LANG_LABELS[i];
            String code = LANG_VALUES[i].length() >= 2 ? LANG_VALUES[i].substring(0, 2) : "";
            for (int j = 0; j < INDIA_LANGS.length; j++) {
                if (INDIA_LANGS[j].equals(code) && label.startsWith(INDIA_LANG_NAMES[j] + " (")) {
                    return indiaLanguageName(code) + label.substring(INDIA_LANG_NAMES[j].length());
                }
            }
            return label;
        }

        static String resolveRegion(String pref, String deviceCountry) {
            return resolveRegion(pref, "", deviceCountry);
        }

        /**
         * The region you picked, else the country the TV is in (from the weather location), else the country in the
         * TV's language setting. A Belgian TV set to English (United States) gets BE, not US.
         */
        static String resolveRegion(String pref, String placeCountry, String deviceCountry) {
            if (pref != null) {
                String p = pref.trim().toUpperCase(java.util.Locale.ROOT);
                if (p.matches("[A-Z]{2}")) return p;
            }
            if (placeCountry != null) {
                String c = placeCountry.trim().toUpperCase(java.util.Locale.ROOT);
                if (c.matches("[A-Z]{2}")) return c;
            }
            if (deviceCountry != null) {
                String c = deviceCountry.trim().toUpperCase(java.util.Locale.ROOT);
                if (c.matches("[A-Z]{2}")) return c;
            }
            return "US";
        }

        static String langCode(String tmdbLang) {
            if (tmdbLang == null || tmdbLang.length() < 2) return "en";
            return tmdbLang.substring(0, 2).toLowerCase(java.util.Locale.ROOT);
        }

        static boolean isEnglish(String tmdbLang) {
            return "en".equals(langCode(tmdbLang));
        }

        static String logoLanguages(String tmdbLang) {
            String code = langCode(tmdbLang);
            return "en".equals(code) ? "en,null" : (code + ",en,null");
        }

        static String stremioUri(String type, String imdbId) {
            if (imdbId == null || !imdbId.startsWith("tt")) return null;
            return "stremio:///detail/" + ("series".equals(type) ? "series" : "movie") + "/" + imdbId;
        }

        /**
         * The link that opens a title's page in VesperTV, as agreed on GitHub #9: both ids when known (the best match),
         * and only real ones. Vesper keeps "tmdb:603" where a title has no IMDb id. Null without any id.
         */
        static String vesperTvUri(String type, String imdbId, long tmdbId) {
            String imdb = Addons.imdbOf(imdbId);
            long tmdb = tmdbId > 0 ? tmdbId : Addons.tmdbOf(imdbId);
            if (imdb == null && tmdb <= 0) return null;
            return "vespertv://title?type=" + ("series".equals(type) ? "series" : "movie")
                    + (imdb == null ? "" : "&imdb=" + imdb) + (tmdb <= 0 ? "" : "&tmdb=" + tmdb);
        }

        /** Whether one of the two ids {@link #vesperTvUri} sends is still unknown. */
        static boolean missesAnId(String imdbId, long tmdbId) {
            return tmdbId <= 0 || Addons.imdbOf(imdbId) == null;
        }

        /**
         * The second country (1.9.0, GitHub #17): titles made there join those made in the content region. A two-letter
         * code that isn't the content region itself; anything else is off (null).
         */
        static String secondRegion(String pref, String region) {
            if (pref == null) return null;
            String p = pref.trim().toUpperCase(java.util.Locale.ROOT);
            return p.matches("[A-Z]{2}") && !p.equals(region) ? p : null;
        }

        /** The Second country picker's choices: Off ("") first, then every region but the content region itself (Codex, 21 Dec). */
        static String[] secondChoices(String region) {
            java.util.List<String> out = new java.util.ArrayList<>(REGION_VALUES.length);
            for (String v : REGION_VALUES) if (v.isEmpty() || !v.equals(region)) out.add(v);
            return out.toArray(new String[0]);
        }

        /** Where the tick and the highlight go in {@link #secondChoices}: the saved country's row, else Off (0). */
        static int choiceIndex(String[] choices, String saved) {
            for (int i = 1; i < choices.length; i++) if (choices[i].equals(saved)) return i;
            return 0;
        }

        /** True for every valid region except the US: the US lists are the default, so only other regions get local picks. */
        static boolean wantsLocal(String region) {
            return region != null && region.matches("[A-Z]{2}") && !"US".equals(region);
        }

        /** A region's name in the texts' language ("Belgium"; "Belgi\u00eb" with Dutch texts), or the code when unknown. */
        static String regionLabel(String region) {
            String r = region == null ? "" : region.trim().toUpperCase(java.util.Locale.ROOT);
            return Tr.countryName(r, countryName(r), Tr.locale());
        }

        /** English country name for a region code ("IN" -> "India"), or the code itself when unknown. */
        static String countryName(String region) {
            String r = region == null ? "" : region.trim().toUpperCase(java.util.Locale.ROOT);
            for (int i = 1; i < REGION_VALUES.length; i++) if (REGION_VALUES[i].equals(r)) return REGION_LABELS[i];
            if (r.matches("[A-Z]{2}")) {
                try {
                    String n = new java.util.Locale.Builder().setRegion(r).build().getDisplayCountry(java.util.Locale.ENGLISH);
                    if (n != null && !n.isEmpty() && !n.equalsIgnoreCase(r)) return n;
                } catch (RuntimeException ignored) {}
            }
            return r;
        }

        /**
         * The country as it reads after "from": "India", "the Netherlands", "the United Kingdom". In another language
         * its name there, without an article (translations write their sentences around that).
         */
        static String countryPhrase(String region) {
            if (!"en".equals(Tr.locale().getLanguage())) return regionLabel(region);
            String n = countryName(region);
            if (n.startsWith("United ") || n.endsWith(" Republic") || n.endsWith(" Islands") || n.endsWith(" Emirates")
                    || n.equals("Netherlands") || n.equals("Philippines") || n.equals("Bahamas") || n.equals("Maldives")
                    || n.equals("Gambia")) {
                return "the " + n;
            }
            return n;
        }

        /**
         * The original language that titles made in the region should be in: one of India's languages, when it was
         * picked as Content language (not Auto) and the region is India. Null otherwise: then Auto, English or any
         * other choice keeps all of the region's languages.
         */
        static String madeHereLanguage(String langPref, String region) {
            if (langPref == null || !"IN".equals(region)) return null;
            String p = langPref.trim();
            if (!p.matches("[a-z]{2}-IN")) return null;
            String code = p.substring(0, 2);
            for (String l : INDIA_LANGS) if (l.equals(code)) return code;
            return null;
        }

        /** The name of one of India's languages in the texts' language ("ta" -> "Tamil"), or the code. */
        static String indiaLanguageName(String code) {
            for (int i = 0; i < INDIA_LANGS.length; i++) {
                if (INDIA_LANGS[i].equals(code)) return Tr.languageName(code, INDIA_LANG_NAMES[i], Tr.locale());
            }
            return code;
        }

        /** Spotlight label for titles made in the region, e.g. "From India" ("Uit Belgi\u00eb" in Dutch). */
        static String fromLabel(String region) {
            String name = countryPhrase(region);
            return Tr.s(R.string.st_from_country, "nl".equals(Tr.locale().getLanguage()) ? dutchArticle(region) + name : name);
        }

        /** Countries that read with "de" after the Dutch "Uit": the Emirates, the Philippines, republics and island groups. */
        private static final String DUTCH_DE = " AE BS CC CF CK DO EH FK FO KM KY MH MP MV PH PN PS SB SC TC TF UM US VG VI ";

        /** The article a country needs after the Dutch "Uit": "het " Verenigd Koninkrijk, "de " Filipijnen, none for Belgi\u00eb. Pure. */
        static String dutchArticle(String region) {
            String r = region == null ? "" : region.trim().toUpperCase(java.util.Locale.ROOT);
            return "GB".equals(r) ? "het " : r.length() == 2 && DUTCH_DE.contains(" " + r + " ") ? "de " : "";
        }

        /** A service page shows a made-in-the-region row only with at least this many titles. */
        static final int MADE_HERE_MIN = 4;

        /** Service page row title: "Series from India", "Movies from the Netherlands". */
        static String madeHereTitle(String type, String region) {
            return "series".equals(type) ? Tr.s(R.string.st_series_from, countryPhrase(region))
                    : Tr.s(R.string.st_movies_from, countryPhrase(region));
        }

        /** The same row in one language: "Tamil series from India", "Hindi movies from India". */
        static String madeHereTitle(String type, String region, String langCode) {
            if (langCode == null) return madeHereTitle(type, region);
            return "series".equals(type) ? Tr.s(R.string.st_lang_series_from, indiaLanguageName(langCode), countryPhrase(region))
                    : Tr.s(R.string.st_lang_movies_from, indiaLanguageName(langCode), countryPhrase(region));
        }
    }

    static String contentLanguage(Context c) {
        String pref = c == null ? "" : U.prefs(c).getString(U.P_TMDB_LANG, "");
        java.util.Locale loc = java.util.Locale.getDefault();
        return LocaleCfg.resolveLanguage(pref, loc.getLanguage(), loc.getCountry());
    }

    static String contentRegion(Context c) {
        String pref = c == null ? "" : U.prefs(c).getString(U.P_TMDB_REGION, "");
        String place = c == null ? "" : U.prefs(c).getString(Weather.P_CC, "");
        return LocaleCfg.resolveRegion(pref, place, java.util.Locale.getDefault().getCountry());
    }

    /** The second country whose titles join the content region's, or null (off). */
    static String secondRegion(Context c) {
        String pref = c == null ? "" : U.prefs(c).getString(U.P_TMDB_REGION2, "");
        return LocaleCfg.secondRegion(pref, contentRegion(c));
    }

    /** What "Auto" means on this TV right now (the region with no pick). */
    static String autoRegion(Context c) {
        String place = c == null ? "" : U.prefs(c).getString(Weather.P_CC, "");
        return LocaleCfg.resolveRegion("", place, java.util.Locale.getDefault().getCountry());
    }

    /**
     * The country ("India") when its content region can't apply because there's no TMDB key, else null. Without a
     * key, service pages use the public catalogs, which don't know the user's country.
     */
    static String regionNeedsKey(Context c) {
        if (c == null || !TextUtils.isEmpty(tmdbKey(c))) return null;
        String r = contentRegion(c);
        return LocaleCfg.wantsLocal(r) ? LocaleCfg.countryPhrase(r) : null;
    }

    /** Non-null (e.g. "US") when this service fell back from the user's region to its home catalog. */
    static String fallbackRegion(String key) {
        synchronized (MEM_LOCK) { return memFallbackRegion.get(key); }
    }

    static void clearMemCache() {
        synchronized (MEM_LOCK) {
            memGen++;
            mem.clear();
            memAt.clear();
            memLang.clear();
            memFallbackRegion.clear();
        }
        searchMem.evictAll();
    }

    /** Services we can show titles for right now. */
    static boolean canBrowse(Context c, Service s) {
        return s.hasCatalog() || !TextUtils.isEmpty(tmdbKey(c));
    }

    interface Cb { void done(List<Row> rows); }

    /** Pure helpers, loadable without Android (Streaming itself builds an LruCache when it loads). */
    static final class Mem {
        private Mem() {}

        /**
         * A cached service page can be shown again: under six hours old and made in the language the texts are in
         * now. Its row titles ("Popular movies") are already translated, so after a TV language change they're made
         * again (Codex's last 1.7.0 review, F2).
         */
        static boolean fresh(Long at, String madeIn, String now, long nowMs) {
            return at != null && nowMs - at < 6 * 3600_000L && now != null && now.equals(madeIn);
        }
    }

    /** The language the row titles are made in now. */
    private static String textLanguage() {
        return Tr.locale().toLanguageTag();
    }

    static void load(Context c, final String key, final Cb cb) {
        List<Row> hit;
        Long at;
        String madeIn;
        synchronized (MEM_LOCK) {
            hit = mem.get(key);
            at = memAt.get(key);
            madeIn = memLang.get(key);
        }
        if (hit != null && Mem.fresh(at, madeIn, textLanguage(), System.currentTimeMillis())) { cb.done(hit); return; }
        final Context app = c.getApplicationContext();
        U.IO.execute(() -> {
            List<Row> rows = loadSync(app, key);
            U.MAIN.post(() -> cb.done(rows));
        });
    }

    /** Network I/O runs unlocked so Settings/UI thread cache clears and reads never stall behind catalog downloads. */
    static List<Row> loadSync(Context c, String key) {
        final int gen;
        synchronized (MEM_LOCK) { gen = memGen; }
        final String langAtStart = textLanguage();
        Service s = find(key);
        String tk = tmdbKey(c);
        List<Row> rows = new ArrayList<>();
        String[] fbRegion = {null};
        if (!TextUtils.isEmpty(tk)) rows = tmdbRows(c, s, tk, fbRegion);
        if (rows.isEmpty() && s.hasCatalog()) rows = catalogRows(c, s);
        final String langNow = textLanguage(); // the language changed while it loaded: shown once, never kept
        synchronized (MEM_LOCK) {
            if (gen == memGen) {
                if (fbRegion[0] != null) memFallbackRegion.put(s.key, fbRegion[0]);
                else memFallbackRegion.remove(s.key);
                if (!rows.isEmpty() && langNow.equals(langAtStart)) {
                    mem.put(key, rows);
                    memAt.put(key, System.currentTimeMillis());
                    memLang.put(key, langNow);
                }
            }
        }
        return rows;
    }

    // ---------------------------------------------------------------- TMDB (same sources as Nuvio)

    private static List<Row> tmdbRows(Context c, Service s, String k, String[] fbRegion) {
        String lang = contentLanguage(c);
        String userRegion = contentRegion(c);
        String second = secondRegion(c); // its titles join the region's (1.9.0), also for the US
        List<Row> madeHere = LocaleCfg.wantsLocal(userRegion) || second != null ? new ArrayList<>() : null;
        String madeHereLang = c == null ? null : LocaleCfg.madeHereLanguage(U.prefs(c).getString(U.P_TMDB_LANG, ""), userRegion);
        List<Row> local = fetchRegionRows(c, s, k, userRegion, lang, madeHere, madeHereLang, second);
        boolean fellBack = false;
        if (local.size() < 2 && !userRegion.equals(s.region)) {
            // Services like Hulu, Peacock, Starz or Tubi don't exist in every country: fall back cleanly to their home catalog.
            List<Row> fallback = fetchRegionRows(c, s, k, s.region, lang, null, null, null);
            if (fallback.size() > local.size()) {
                local = fallback;
                fellBack = true;
            }
        }
        if (fellBack) fbRegion[0] = s.region;
        List<Row> rows = new ArrayList<>();
        // Outside the US, titles made in the region come first: popularity is worldwide, so they'd sit far down.
        if (!fellBack && madeHere != null) rows.addAll(madeHere);
        if (s.tmdbList > 0 && (userRegion.equals(s.region) || fellBack)) {
            add(rows, Tr.s(R.string.st_row_top10_movies), parseTmdb(cachedGet(c,
                    "https://api.themoviedb.org/3/list/" + s.tmdbList + "?api_key=" + k + "&language=" + lang, "items"), "movie", s));
        }
        rows.addAll(local);
        return rows;
    }

    /**
     * The service's rows in one region. When madeHere isn't null, it also fetches the series and films made in that
     * region and puts those rows there (only rows with enough titles to look like a row). With madeHereLang (one of
     * India's languages, see LocaleCfg#madeHereLanguage) those rows are in that language when it has enough titles.
     * With {@code second} (1.9.0, GitHub #17) the titles made in that country that stream on the service in the region
     * get rows of their own after the region's; the region's own made-here rows only where it {@link LocaleCfg#wantsLocal}.
     */
    private static List<Row> fetchRegionRows(Context c, Service s, String k, String region, String lang, List<Row> madeHere,
                                             String madeHereLang, String second) {
        String base = "https://api.themoviedb.org/3";
        String prov = "&with_watch_providers=" + Uri.encode(s.providers) + "&watch_region=" + region + "&language=" + lang;
        String origin = "&with_origin_country=" + region;
        boolean here = madeHere != null && LocaleCfg.wantsLocal(region);
        boolean also = madeHere != null && second != null;
        String alsoOrigin = "&with_origin_country=" + second;
        String[] urls = new String[] {
                base + "/discover/tv?api_key=" + k + prov + "&sort_by=popularity.desc&vote_count.gte=25",
                base + "/discover/movie?api_key=" + k + prov + "&sort_by=popularity.desc&vote_count.gte=25",
                base + "/discover/tv?api_key=" + k + prov + "&sort_by=first_air_date.desc&vote_count.gte=5",
                base + "/discover/movie?api_key=" + k + prov + "&sort_by=primary_release_date.desc&vote_count.gte=5&without_genres=99",
                base + "/discover/movie?api_key=" + k + prov + "&sort_by=vote_average.desc&vote_count.gte=300",
                !here ? null : base + "/discover/tv?api_key=" + k + prov + origin + "&sort_by=popularity.desc&vote_count.gte=15",
                !here ? null : base + "/discover/movie?api_key=" + k + prov + origin
                        + "&sort_by=popularity.desc&vote_count.gte=25&with_runtime.gte=60&without_genres=99",
                !here || madeHereLang == null ? null : base + "/discover/tv?api_key=" + k + prov + origin
                        + "&with_original_language=" + madeHereLang + "&sort_by=popularity.desc&vote_count.gte=15",
                !here || madeHereLang == null ? null : base + "/discover/movie?api_key=" + k + prov + origin
                        + "&with_original_language=" + madeHereLang
                        + "&sort_by=popularity.desc&vote_count.gte=25&with_runtime.gte=60&without_genres=99",
                !also ? null : base + "/discover/tv?api_key=" + k + prov + alsoOrigin + "&sort_by=popularity.desc&vote_count.gte=15",
                !also ? null : base + "/discover/movie?api_key=" + k + prov + alsoOrigin
                        + "&sort_by=popularity.desc&vote_count.gte=25&with_runtime.gte=60&without_genres=99"
        };
        JSONObject[] res = cachedObjAll(c, urls, 6 * 3600_000L);
        if (madeHere != null) {
            Row tv = row(LocaleCfg.madeHereTitle("series", region), "series", s, region, urls, res, 5, null);
            Row films = row(LocaleCfg.madeHereTitle("movie", region), "movie", s, region, urls, res, 6, null);
            if (madeHereLang != null) {
                // the picked language first; with too few titles in it, all of the region's languages as with Auto
                Row tvIn = row(LocaleCfg.madeHereTitle("series", region, madeHereLang), "series", s, region, urls, res, 7, madeHereLang);
                Row filmsIn = row(LocaleCfg.madeHereTitle("movie", region, madeHereLang), "movie", s, region, urls, res, 8, madeHereLang);
                if (tvIn.items.size() >= LocaleCfg.MADE_HERE_MIN) tv = tvIn;
                if (filmsIn.items.size() >= LocaleCfg.MADE_HERE_MIN) films = filmsIn;
            }
            add(madeHere, tv, LocaleCfg.MADE_HERE_MIN);
            add(madeHere, films, LocaleCfg.MADE_HERE_MIN);
            if (also) { // the second country's, after the region's
                add(madeHere, row(LocaleCfg.madeHereTitle("series", second), "series", s, region, urls, res, 9, second), LocaleCfg.MADE_HERE_MIN);
                add(madeHere, row(LocaleCfg.madeHereTitle("movie", second), "movie", s, region, urls, res, 10, second), LocaleCfg.MADE_HERE_MIN);
            }
        }
        List<Row> rows = new ArrayList<>();
        add(rows, row(Tr.s(R.string.st_row_popular_series), "series", s, region, urls, res, 0, null), 1);
        add(rows, row(Tr.s(R.string.st_row_popular_movies), "movie", s, region, urls, res, 1, null), 1);
        add(rows, row(Tr.s(R.string.st_row_new_series), "series", s, region, urls, res, 2, null), 1);
        add(rows, row(Tr.s(R.string.st_row_new_movies), "movie", s, region, urls, res, 3, null), 1);
        add(rows, row(Tr.s(R.string.st_row_top_rated), "movie", s, region, urls, res, 4, null), 1);
        return rows;
    }

    /**
     * The row TMDB's answer {@code n} makes: with more pages behind it, it knows which row it is and its address.
     * {@code picked}: the second country or the language it's for, part of which row it is, or after another choice in
     * Settings the same place would be another list under the old name.
     */
    private static Row row(String title, String type, Service s, String region, String[] urls, JSONObject[] res, int n, String picked) {
        JSONArray a = res[n] == null ? null : res[n].optJSONArray("results");
        boolean more = a != null && SeeAll.offeredPages(a.length(), res[n].optInt("total_pages"));
        return new Row(title, parseTmdb(a, type, s), more ? region + "." + n + (picked == null ? "" : "." + picked) : null, more ? urls[n] : null);
    }

    /** See all (1.9.2): what TMDB has of a row after the {@code received} titles so far. Null: no answer, and no saved one. */
    static JSONArray nextPage(Context c, Row r, int received) {
        return cachedGet(c, r.from + "&page=" + SeeAll.page(received), "results");
    }

    /** {@link #nextPage}'s titles, of the same kind as the row's own. */
    static List<Nuvio.Item> titles(JSONArray page, Row r, Service s) {
        return parseTmdb(page, r.items.get(0).type, s);
    }

    private static void add(List<Row> rows, Row r, int least) {
        if (r.items.size() >= least) rows.add(r);
    }

    private static void add(List<Row> rows, String title, List<Nuvio.Item> items) {
        add(rows, new Row(title, items), 1);
    }

    private static List<Nuvio.Item> parseTmdb(JSONArray arr, String fallbackType, Service s) {
        List<Nuvio.Item> out = new ArrayList<>();
        if (arr == null) return out;
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String mt = o.optString("media_type", "");
            if ("person".equals(mt)) continue;
            String type = "tv".equals(mt) ? "series" : "movie".equals(mt) ? "movie" : fallbackType;
            Nuvio.Item it = new Nuvio.Item();
            it.pkg = U.NUVIO;
            it.type = type;
            it.tmdbId = o.optLong("id");
            it.imdbId = "tmdb:" + it.tmdbId;
            it.title = o.optString("movie".equals(type) ? "title" : "name", o.optString("title", o.optString("name")));
            it.origTitle = o.optString("movie".equals(type) ? "original_title" : "original_name", null);
            if (TextUtils.isEmpty(it.title) || it.tmdbId == 0) continue;
            it.desc = o.optString("overview", null);
            String bd = o.optString("backdrop_path", null), ps = o.optString("poster_path", null);
            if (bd != null && !"null".equals(bd)) { it.poster = "https://image.tmdb.org/t/p/original" + bd; it.thumb = "https://image.tmdb.org/t/p/w780" + bd; }
            if (ps != null && !"null".equals(ps)) it.posterTall = "https://image.tmdb.org/t/p/w342" + ps;
            String date = o.optString("movie".equals(type) ? "release_date" : "first_air_date", "");
            if (date.length() >= 4) it.year = date.substring(0, 4);
            double v = o.optDouble("vote_average", 0);
            if (v > 0 && o.optInt("vote_count", 0) >= 25) {
                it.vote = (float) v;
                it.rating = "★ " + String.format(java.util.Locale.ROOT, "%.1f", v);
            }
            JSONArray gi = o.optJSONArray("genre_ids");
            if (gi != null) {
                List<String> gs = new ArrayList<>();
                for (int g = 0; g < gi.length() && gs.size() < 2; g++) { String gn = genreName(gi.optInt(g)); if (gn != null) gs.add(gn); }
                if (!gs.isEmpty()) it.genre = TextUtils.join(", ", gs);
            }
            it.channel = s == null ? null : s.name;
            out.add(it);
        }
        return out;
    }

    /** Title logo (the film's own wordmark) from TMDB, preferring the user's content language, then English. */
    static String tmdbLogo(Context c, Nuvio.Item it) {
        String k = tmdbKey(c), title = it.tmdbPath();
        if (TextUtils.isEmpty(k) || title == null) return null;
        String prefLang = LocaleCfg.langCode(contentLanguage(c));
        JSONArray logos = cachedGet(c, "https://api.themoviedb.org/3/" + title
                + "/images?api_key=" + k + "&include_image_language=" + LocaleCfg.logoLanguages(prefLang), "logos");
        if (logos == null || logos.length() == 0) return null;
        String bestRaster = null, bestSvg = null;
        double bestRasterScore = -1e9, bestSvgScore = -1e9;
        for (int i = 0; i < logos.length(); i++) {
            JSONObject o = logos.optJSONObject(i);
            if (o == null) continue;
            String path = o.optString("file_path", "");
            if (TextUtils.isEmpty(path)) continue;
            String lower = path.toLowerCase(java.util.Locale.ROOT);
            boolean isSvg = lower.endsWith(".svg");
            String lang = o.optString("iso_639_1", "");
            double ar = o.optDouble("aspect_ratio", 2.0);
            int w = o.optInt("width", 0);
            double vote = o.optDouble("vote_average", 0.0);
            double langScore = prefLang.equals(lang) ? 120.0 : ("en".equals(lang) ? 100.0 : 0.0);
            double score = langScore
                    + (ar >= 1.25 && ar <= 6.5 ? 30.0 : 0.0)
                    + (w >= 300 ? 15.0 : 0.0)
                    + vote * 2.0
                    - i * 0.25;
            if (isSvg) {
                if (score > bestSvgScore) { bestSvgScore = score; bestSvg = path; }
            } else {
                if (score > bestRasterScore) { bestRasterScore = score; bestRaster = path; }
            }
        }
        String chosen = bestRaster != null ? bestRaster
                : (bestSvg != null ? bestSvg.substring(0, bestSvg.length() - 4) + ".png" : null);
        return chosen == null ? null : "https://image.tmdb.org/t/p/w500" + chosen;
    }

    /**
     * A second clean picture of a title for Ambient (1.9.0), from the same TMDB answer as its logo (cached 6 hours):
     * see {@link FilmPictures#choose}. Null without a key, without a sure TMDB id, or when none fits. Background thread.
     */
    static String tmdbAlternate(Context c, Nuvio.Item it, String first) {
        String k = tmdbKey(c), title = it == null ? null : it.tmdbPath();
        if (TextUtils.isEmpty(k) || title == null || FilmPictures.tmdbFile(first) == null) return null;
        String prefLang = LocaleCfg.langCode(contentLanguage(c));
        JSONArray all = cachedGet(c, "https://api.themoviedb.org/3/" + title
                + "/images?api_key=" + k + "&include_image_language=" + LocaleCfg.logoLanguages(prefLang), "backdrops");
        if (all == null || all.length() == 0) return null;
        List<FilmPictures.Backdrop> list = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o == null) continue;
            list.add(new FilmPictures.Backdrop(o.optString("file_path", ""), o.isNull("iso_639_1") ? null : o.optString("iso_639_1", ""),
                    o.optInt("width", 0), o.optDouble("aspect_ratio", 0), o.optInt("vote_count", 0), o.optDouble("vote_average", 0)));
        }
        return Art.backdrop(FilmPictures.choose(list, first));
    }

    // ---------------------------------------------------------------- Continue watching helpers

    /**
     * Finds each Continue-watching title on TMDB (cached) and marks kids' titles: Kids or Animation, or Family first,
     * never with Drama, Crime, Horror or Thriller. A title its app named exactly (see Nuvio.Resume.exactIds) is
     * found by its TMDB id, or its IMDb id, and gets TMDB's large backdrop from that same answer: the app's own can be
     * a small still, or a portrait poster (1.8.0). Others are found by name.
     */
    static void classify(Context c, List<Nuvio.Item> list) {
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k)) return;
        String base = "https://api.themoviedb.org/3/search/";
        for (Nuvio.Item it : list) {
            try {
                List<Integer> genres = new ArrayList<>();
                if (it.matchId > 0 && ("tv".equals(it.matchType) || "movie".equals(it.matchType))) {
                    JSONObject d = cachedObj(c, "https://api.themoviedb.org/3/" + it.matchType + "/" + it.matchId + "?api_key=" + k);
                    JSONArray g = d == null ? null : d.optJSONArray("genres");
                    if (g != null) for (int i = 0; i < g.length(); i++) {
                        JSONObject x = g.optJSONObject(i);
                        if (x != null) genres.add(x.optInt("id"));
                    }
                    if (d != null) it.wide = Art.backdrop(d.optString("backdrop_path", null));
                } else {
                    boolean series = it.numbered || (!TextUtils.isEmpty(it.episode) && it.episode.matches("^S\\d+ E\\d+.*")) || "series".equals(it.type);
                    JSONObject o = null;
                    if (!TextUtils.isEmpty(it.imdbId) && it.imdbId.matches("tt\\d+")) {
                        JSONObject f = cachedObj(c, "https://api.themoviedb.org/3/find/" + it.imdbId + "?api_key=" + k + "&external_source=imdb_id");
                        JSONArray want = f == null ? null : f.optJSONArray(series ? "tv_results" : "movie_results");
                        JSONArray other = f == null ? null : f.optJSONArray(series ? "movie_results" : "tv_results");
                        if (want != null && want.optJSONObject(0) != null) {
                            o = want.optJSONObject(0);
                        } else if (other != null && other.optJSONObject(0) != null) {
                            o = other.optJSONObject(0);
                            series = !series;
                        }
                        if (o != null && o.optLong("id", 0) <= 0) o = null;
                        if (o != null) it.wide = Art.backdrop(o.optString("backdrop_path", null));
                    }
                    final boolean byName = o == null;
                    if (byName) { // good enough to sort by, but a namesake's picture or logo would be the wrong film's
                        JSONArray r = cachedGet(c, base + (series ? "tv" : "movie") + "?api_key=" + k + "&query=" + Uri.encode(it.title)
                                + (!series && !TextUtils.isEmpty(it.year) ? "&year=" + it.year : ""), "results");
                        if ((r == null || r.length() == 0) && !series) {
                            r = cachedGet(c, base + "tv?api_key=" + k + "&query=" + Uri.encode(it.title), "results");
                            series = r != null && r.length() > 0;
                        }
                        o = r == null ? null : r.optJSONObject(0);
                    }
                    if (o == null) continue;
                    it.matched(o.optLong("id"), series); // the kind it was found as, also when its row said the other
                    it.guessed = byName;
                    JSONArray g = o.optJSONArray("genre_ids");
                    if (g != null) for (int i = 0; i < g.length(); i++) genres.add(g.optInt(i));
                }
                Set<Integer> gs = new HashSet<>(genres);
                boolean grown = gs.contains(18) || gs.contains(80) || gs.contains(27) || gs.contains(53) || gs.contains(10768);
                boolean familyFirst = !genres.isEmpty() && genres.get(0) == 10751;
                it.kids = !grown && (gs.contains(10762) || gs.contains(16) || familyFirst);
            } catch (Throwable ignored) {}
        }
    }

    /** A recommendation from TMDB based on the most recent grown-up title you're watching (a different one each day). */
    static Nuvio.Item becauseYouWatched(Context c, List<Nuvio.Item> cw) {
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k)) return null;
        String lang = contentLanguage(c);
        Set<String> watching = new HashSet<>();
        Set<String> watchingIds = new HashSet<>();
        for (Nuvio.Item it : cw) {
            if (!TextUtils.isEmpty(it.title)) watching.add(it.title.toLowerCase(java.util.Locale.ROOT));
            if (!TextUtils.isEmpty(it.origTitle)) watching.add(it.origTitle.toLowerCase(java.util.Locale.ROOT));
            long id = it.tmdbId > 0 ? it.tmdbId : it.matchId;
            if (id > 0) watchingIds.add(HomeActivity.mediaType(it) + ":" + id);
        }
        for (Nuvio.Item src : cw) {
            if (src.kids || src.matchId == 0) continue;
            List<Nuvio.Item> recs = new ArrayList<>();
            for (Nuvio.Item it : parseTmdb(cachedGet(c, "https://api.themoviedb.org/3/" + src.matchType + "/" + src.matchId
                    + "/recommendations?api_key=" + k + "&language=" + lang, "results"), "tv".equals(src.matchType) ? "series" : "movie", null)) {
                boolean dupId = it.tmdbId > 0 && watchingIds.contains(HomeActivity.mediaType(it) + ":" + it.tmdbId);
                boolean dupTitle = (!TextUtils.isEmpty(it.title) && watching.contains(it.title.toLowerCase(java.util.Locale.ROOT)))
                        || (!TextUtils.isEmpty(it.origTitle) && watching.contains(it.origTitle.toLowerCase(java.util.Locale.ROOT)));
                if (!TextUtils.isEmpty(it.poster) && !dupId && !dupTitle) recs.add(it);
            }
            if (recs.isEmpty()) return null;
            Nuvio.Item pick = recs.get((int) ((System.currentTimeMillis() / 86400000L) % Math.min(5, recs.size())));
            pick.channel = Tr.s(R.string.st_because_watched, src.title);
            pick.watchedPick = true;
            return pick;
        }
        return null;
    }

    // ---------------------------------------------------------------- trending (home spotlight)

    /** Spotlight labels: the list a title came from (texts in strings.xml, read when the list is made). */
    static final int SPOT_TRENDING = R.string.st_spot_trending, SPOT_TODAY = R.string.st_spot_today, SPOT_NEW = R.string.st_spot_new,
            SPOT_POPULAR = R.string.st_spot_popular;
    /** Films that came out to stream, rent or buy in the content region lately (TMDB's digital release, type 4). */
    static final int SPOT_HOME = R.string.st_spot_home;
    private static final Object SPOT_LOCK = new Object();

    /** Pure spotlight batching helpers kept in a nested class so host-JVM tests don't trigger Streaming's Android static fields. */
    static final class Spot {
        private Spot() {}

        /** The most titles in one batch; all of them go to the back of the next (only 12 until 1.7.1; GitHub #12). */
        static final int SIZE = 24;

        /** Local-time-aligned batch number: Daily flips at local midnight, 6 hours at 00/06/12/18. */
        static long batch(long nowMs, int tzOffsetMs, int minutes) {
            int m = Math.max(60, minutes);
            return (nowMs + tzOffsetMs) / (m * 60_000L);
        }

        static long currentBatch(int minutes) {
            long now = System.currentTimeMillis();
            return batch(now, java.util.TimeZone.getDefault().getOffset(now), minutes);
        }

        static String itemKey(Nuvio.Item it) {
            return (it.type == null ? "" : it.type) + ":" + it.tmdbId;
        }

        static List<Nuvio.Item> dedupe(List<Nuvio.Item> items) {
            List<Nuvio.Item> out = new ArrayList<>(items.size());
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (Nuvio.Item it : items) {
                if (seen.add(itemKey(it))) out.add(it);
            }
            return out;
        }

        /** Deterministically shuffles a source list for a batch and moves recently shown titles to the back. */
        static List<Nuvio.Item> shuffle(List<Nuvio.Item> items, long seed, java.util.Set<String> prevKeys) {
            List<Nuvio.Item> shuffled = new ArrayList<>(items);
            java.util.Collections.shuffle(shuffled, new java.util.Random(seed));
            if (prevKeys == null || prevKeys.isEmpty()) return shuffled;
            List<Nuvio.Item> fresh = new ArrayList<>(shuffled.size());
            List<Nuvio.Item> back = new ArrayList<>();
            for (Nuvio.Item it : shuffled) {
                if (prevKeys.contains(itemKey(it))) back.add(it);
                else fresh.add(it);
            }
            fresh.addAll(back);
            return fresh;
        }

        static java.util.Set<String> parseKeys(String csv) {
            java.util.Set<String> out = new java.util.HashSet<>();
            if (csv == null || csv.isEmpty()) return out;
            for (String s : csv.split(",")) {
                String t = s.trim();
                if (!t.isEmpty()) out.add(t);
            }
            return out;
        }

        static String joinKeys(List<Nuvio.Item> items, int max) {
            StringBuilder sb = new StringBuilder();
            int n = Math.min(items.size(), max);
            for (int i = 0; i < n; i++) {
                if (i > 0) sb.append(',');
                sb.append(itemKey(items.get(i)));
            }
            return sb.toString();
        }

        /** How far back "New at home" looks: films that came out to stream, rent or buy in the last 45 days. */
        static final int HOME_DAYS = 45;

        /** The first day "New at home" looks at: HOME_DAYS before {@code to}; {@code from} if {@code to} isn't a date. */
        static String homeFrom(String to, String from) {
            java.time.LocalDate t = Dates.parse(to);
            return t == null ? from : t.minusDays(HOME_DAYS).toString();
        }

        /**
         * "New at home": films whose digital release (TMDB type 4: to stream, rent or buy) in the region was in the last
         * HOME_DAYS days. With region set, release_date is that country's date for the release types asked for.
         */
        static String newAtHome(String api, String k, String lang, String region, String from, String to) {
            return api + "discover/movie?api_key=" + k + "&language=" + lang + "&region=" + region
                    + "&with_release_type=4&release_date.gte=" + homeFrom(to, from) + "&release_date.lte=" + to
                    + "&sort_by=popularity.desc&vote_count.gte=" + (LocaleCfg.wantsLocal(region) ? 10 : 25)
                    + "&without_genres=99";
        }

        /**
         * New films as before 1.6.0, for a region with too few films new at home: the US by their primary release
         * date, other regions by their own release dates there (2 limited, 3 cinemas, 4 online).
         */
        static String newFallback(String api, String k, String lang, String region, String from, String to) {
            String lp = "&language=" + lang;
            if (!LocaleCfg.wantsLocal(region)) {
                return api + "discover/movie?api_key=" + k + lp + "&region=" + region + "&primary_release_date.gte=" + from
                        + "&primary_release_date.lte=" + to + "&sort_by=popularity.desc&vote_count.gte=25&without_genres=99";
            }
            return api + "discover/movie?api_key=" + k + lp + "&region=" + region + "&release_date.gte=" + from
                    + "&release_date.lte=" + to + "&with_release_type=2%7C3%7C4&sort_by=popularity.desc&vote_count.gte=10"
                    + "&without_genres=99";
        }

        /** Talk shows, soaps, news and reality fill TMDB's TV charts but make poor spotlight titles. */
        static final String TV_SKIP = "&without_genres=10763,10764,10766,10767";
        /** Titles included in a subscription, free, or free with ads in the watch_region (not only to rent or buy). */
        static final String STREAMS = "&with_watch_monetization_types=flatrate%7Cfree%7Cads";

        /**
         * The spotlight's TMDB lists: 0-2 trending (worldwide: TMDB has no per-country trending), 3 films new at home
         * in the region (see {@link #newAtHome}; {@link #newFallback} fills in when there are too few), 4 new series,
         * 5 popular films, 6 popular series, 7 films made in the region, 8 series made there. A null entry is skipped.
         * The US keeps its other lists. Other regions get films and series that stream there, and titles made there.
         */
        static String[] urls(String api, String k, String lang, String region, int typeMode,
                             String from, String to, String aired, String localFrom) {
            return urls(api, k, lang, region, typeMode, from, to, aired, localFrom, null);
        }

        /**
         * As above; with madeHereLang (one of India's languages, see LocaleCfg#madeHereLanguage) lists 7 and 8 keep
         * to titles in that language, and 9 and 10 are the region's titles in every language, to fill in when the
         * language has too few.
         */
        static String[] urls(String api, String k, String lang, String region, int typeMode,
                             String from, String to, String aired, String localFrom, String madeHereLang) {
            boolean films = typeMode != 2, series = typeMode != 1;
            String seg = typeMode == 1 ? "movie" : (typeMode == 2 ? "tv" : "all");
            String lp = "&language=" + lang;
            String[] u = new String[9];
            u[0] = api + "trending/" + seg + "/week?api_key=" + k + lp;
            u[1] = api + "trending/" + seg + "/week?api_key=" + k + "&page=2" + lp;
            u[2] = api + "trending/" + seg + "/day?api_key=" + k + lp;
            if (!LocaleCfg.wantsLocal(region)) {
                u[3] = films ? newAtHome(api, k, lang, region, from, to) : null;
                u[4] = series ? api + "discover/tv?api_key=" + k + lp + "&first_air_date.gte=" + from
                        + "&first_air_date.lte=" + to + "&sort_by=popularity.desc&vote_count.gte=25" + TV_SKIP : null;
                u[5] = films ? api + "movie/popular?api_key=" + k + lp + "&region=" + region : null;
                u[6] = series ? api + "discover/tv?api_key=" + k + lp + "&air_date.gte=" + aired
                        + "&sort_by=popularity.desc&vote_count.gte=200" + TV_SKIP : null;
                return u;
            }
            String streams = "&watch_region=" + region + STREAMS;
            u[3] = films ? newAtHome(api, k, lang, region, from, to) : null;
            u[4] = series ? api + "discover/tv?api_key=" + k + lp + streams + "&first_air_date.gte=" + from
                    + "&first_air_date.lte=" + to + "&sort_by=popularity.desc&vote_count.gte=10" + TV_SKIP : null;
            u[5] = films ? api + "discover/movie?api_key=" + k + lp + streams
                    + "&sort_by=popularity.desc&vote_count.gte=100&without_genres=99" : null;
            u[6] = series ? api + "discover/tv?api_key=" + k + lp + streams + "&air_date.gte=" + aired
                    + "&sort_by=popularity.desc&vote_count.gte=50" + TV_SKIP : null;
            u[7] = films ? madeInFilms(api, k, lp, region, localFrom, to) : null;
            u[8] = series ? madeInSeries(api, k, lp, region, aired, to) : null;
            if (madeHereLang == null || !madeHereLang.matches("[a-z]{2}")) return u;
            String only = "&with_original_language=" + madeHereLang;
            String[] w = java.util.Arrays.copyOf(u, 11);
            w[9] = u[7];
            w[10] = u[8];
            w[7] = u[7] == null ? null : u[7] + only;
            w[8] = u[8] == null ? null : u[8] + only;
            return w;
        }

        /** Films made in a country in the last two years (from localFrom), most popular first: list 7. */
        static String madeInFilms(String api, String k, String lp, String country, String localFrom, String to) {
            return api + "discover/movie?api_key=" + k + lp + "&with_origin_country=" + country
                    + "&primary_release_date.gte=" + localFrom + "&primary_release_date.lte=" + to
                    + "&sort_by=popularity.desc&vote_count.gte=10&without_genres=99";
        }

        /** Series made in a country that aired in the last year, most popular first: list 8. */
        static String madeInSeries(String api, String k, String lp, String country, String aired, String to) {
            return api + "discover/tv?api_key=" + k + lp + "&with_origin_country=" + country
                    + "&air_date.gte=" + aired + "&air_date.lte=" + to
                    + "&sort_by=popularity.desc&vote_count.gte=10" + TV_SKIP;
        }

        /**
         * The second country's lists (1.9.0, GitHub #17), as lists 7 and 8 for the region: films, then series (null
         * when the spotlight shows only the other kind). None without a second country.
         */
        static String[] secondUrls(String api, String k, String lang, String second, int typeMode,
                                   String to, String aired, String localFrom) {
            if (second == null || !second.matches("[A-Z]{2}")) return new String[0];
            String lp = "&language=" + lang;
            return new String[] {
                    typeMode != 2 ? madeInFilms(api, k, lp, second, localFrom, to) : null,
                    typeMode != 1 ? madeInSeries(api, k, lp, second, aired, to) : null};
        }

        /**
         * Where the made-here answers are, by what was asked (1.9.0): {@code asked} lists for the region (11 with a
         * picked Indian language, whose 9 and 10 are the region's titles in every language), then {@code seconds}
         * for the second country. Films and series of the region in every language, then of the second country; -1
         * for none.
         */
        static int[] madeHereSlots(int asked, int seconds) {
            boolean all = asked > 10, second = seconds == 2;
            return new int[] {all ? 9 : -1, all ? 10 : -1, second ? asked : -1, second ? asked + 1 : -1};
        }

        /** Two lists taking turns, a's first (in Spot, which the tests can load without Android). */
        static List<Nuvio.Item> alternate(List<Nuvio.Item> a, List<Nuvio.Item> b) {
            List<Nuvio.Item> out = new ArrayList<>(a.size() + b.size());
            for (int i = 0; i < Math.max(a.size(), b.size()); i++) {
                if (i < a.size()) out.add(a.get(i));
                if (i < b.size()) out.add(b.get(i));
            }
            return out;
        }

        /**
         * The region's made-here titles (1.9.0): its own; with too few in a picked language, its titles in every
         * language after them ({@code all}, null without one).
         */
        static List<Nuvio.Item> madeHere(List<Nuvio.Item> region, List<Nuvio.Item> all) {
            if (all == null || region.size() >= LocaleCfg.MADE_HERE_MIN) return region;
            List<Nuvio.Item> both = new ArrayList<>(region);
            both.addAll(all);
            return dedupe(both);
        }

        /**
         * The region's and the second country's titles taking turns (1.9.0), each list shuffled on its own first: one
         * shuffle of both together let the longer list crowd the other out (the Shield, 21 Dec: Belgium's 28 against
         * France's 8 gave France 1 title in 24). A title made in both keeps the region's label. {@code second} null: off.
         */
        static List<Nuvio.Item> takeTurns(List<Nuvio.Item> region, List<Nuvio.Item> second) {
            if (second == null || second.isEmpty()) return region;
            java.util.Set<String> mine = new java.util.HashSet<>();
            for (Nuvio.Item it : region) mine.add(itemKey(it));
            List<Nuvio.Item> theirs = new ArrayList<>(second.size());
            for (Nuvio.Item it : second) if (!mine.contains(itemKey(it))) theirs.add(it);
            return dedupe(alternate(region, theirs));
        }

        /** Trending, new, trending, popular. With titles made in the region: trending, local, new, trending, local, popular. */
        static final int[] CYCLE = {0, 1, 0, 2}, CYCLE_LOCAL = {0, 3, 1, 0, 3, 2};

        /**
         * Up to max titles, taken from the lists in the order the cycle names them (0 = the first list). When a list
         * runs out, the next one fills its turn. A title is never picked twice.
         */
        static List<Nuvio.Item> mix(List<List<Nuvio.Item>> lists, int[] cycle, int max) {
            List<Nuvio.Item> out = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            int n = lists.size();
            int[] pos = new int[n];
            for (int slot = 0; out.size() < max; slot++) {
                boolean left = false;
                for (int i = 0; i < n && !left; i++) left = pos[i] < lists.get(i).size();
                if (!left) break;
                int want = cycle[slot % cycle.length];
                Nuvio.Item pick = null;
                for (int tries = 0; tries < n && pick == null; tries++, want = (want + 1) % n) {
                    List<Nuvio.Item> src = lists.get(want);
                    while (pick == null && pos[want] < src.size()) {
                        Nuvio.Item it = src.get(pos[want]++);
                        if (seen.add(itemKey(it))) pick = it;
                    }
                }
                if (pick != null) out.add(pick);
            }
            return out;
        }

        /**
         * A batch from the spotlight's lists (trending, new, popular, made in the region): first only titles that
         * weren't in the last batch, whichever list they're in; its titles fill the places left over. Until
         * 1.7.1-beta.5 a short list gave its old titles while the others still had new ones (GitHub #12).
         */
        static List<Nuvio.Item> batch(List<List<Nuvio.Item>> lists, java.util.Set<String> last, int max) {
            int[] cycle = lists.get(3).isEmpty() ? CYCLE : CYCLE_LOCAL;
            List<List<Nuvio.Item>> unseen = new ArrayList<>();
            for (List<Nuvio.Item> list : lists) {
                List<Nuvio.Item> keep = new ArrayList<>();
                for (Nuvio.Item it : list) if (!last.contains(itemKey(it))) keep.add(it);
                unseen.add(keep);
            }
            List<Nuvio.Item> out = mix(unseen, cycle, max);
            java.util.Set<String> in = new java.util.HashSet<>();
            for (Nuvio.Item it : out) in.add(itemKey(it));
            if (out.size() < max) {
                for (Nuvio.Item it : mix(lists, cycle, Integer.MAX_VALUE)) if (out.size() < max && in.add(itemKey(it))) out.add(it);
            }
            return out;
        }
    }

    /**
     * The Home spotlight: TMDB's trending films and series (week pages 1-2 + day), with titles released
     * in the last two months and the most popular ones mixed in (trending, new, trending, popular, ...).
     * Outside the US, new and popular follow the content region, and titles made there take turns with
     * trending (see {@link Spot#urls}). Batches follow the user's "New titles every" setting,
     * deterministically shuffled per batch; the previous batch's titles only fill up what's left.
     */
    static List<Nuvio.Item> trending(Context c) {
        int rev;
        String id;
        synchronized (Profiles.class) {
            rev = Profiles.revision(c);
            id = Profiles.activeId(c);
        }
        return trending(c, rev, id);
    }

    static List<Nuvio.Item> trending(Context c, int expectedProfileRev, String expectedProfileId) {
        String k = tmdbKey(c);
        List<Nuvio.Item> out = new ArrayList<>();
        if (TextUtils.isEmpty(k)) return out;
        android.content.SharedPreferences p = U.prefs(c);
        final int typeMode, minTenths, refreshMin;
        final String lang, region, madeHereLang, second;
        synchronized (Profiles.class) {
            if (!ForYou.sameProfile(expectedProfileRev, expectedProfileId, Profiles.revision(c), Profiles.activeId(c))) {
                return out;
            }
            typeMode = p.getInt(U.P_SPOT_TYPE, 0); // 0=all, 1=movies, 2=series
            minTenths = p.getInt(U.P_SPOT_MIN_RATING, 65); // 0=off, 65=6.5+, 70=7.0+, 75=7.5+
            refreshMin = Math.max(60, p.getInt(U.P_SPOT_REFRESH, 360));
            lang = contentLanguage(c);
            region = contentRegion(c);
            madeHereLang = LocaleCfg.madeHereLanguage(p.getString(U.P_TMDB_LANG, ""), region);
            second = LocaleCfg.secondRegion(p.getString(U.P_TMDB_REGION2, ""), region);
        }
        long batch = Spot.currentBatch(refreshMin);
        long maxAgeMs = Math.min(6 * 3600_000L, refreshMin * 60_000L);
        boolean films = typeMode != 2, series = typeMode != 1;
        String fallback = typeMode == 2 ? "series" : "movie";
        String api = "https://api.themoviedb.org/3/";

        java.text.SimpleDateFormat day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT);
        long now = System.currentTimeMillis();
        String to = day.format(new java.util.Date(now)), from = day.format(new java.util.Date(now - 60L * 86_400_000L));
        String aired = day.format(new java.util.Date(now - 365L * 86_400_000L));
        String localFrom = day.format(new java.util.Date(now - 730L * 86_400_000L));

        String[] urls = Spot.urls(api, k, lang, region, typeMode, from, to, aired, localFrom, madeHereLang);
        String[] seconds = Spot.secondUrls(api, k, lang, second, typeMode, to, aired, localFrom);
        String[] asked = java.util.Arrays.copyOf(urls, urls.length + seconds.length);
        System.arraycopy(seconds, 0, asked, urls.length, seconds.length);
        JSONArray[] res = cachedGetAll(c, asked, "results", maxAgeMs);

        List<Nuvio.Item> none = new ArrayList<>();
        List<Nuvio.Item> weekTrend = new ArrayList<>();
        weekTrend.addAll(parseTmdb(res[0], fallback, null));
        weekTrend.addAll(parseTmdb(res[1], fallback, null));
        List<Nuvio.Item> labelledTrend = new ArrayList<>();
        labelledTrend.addAll(spotList(weekTrend, Tr.t(SPOT_TRENDING), minTenths));
        labelledTrend.addAll(spotList(parseTmdb(res[2], fallback, null), Tr.t(SPOT_TODAY), minTenths));
        List<Nuvio.Item> trendBase = Spot.dedupe(labelledTrend);
        // Films new at home in the region; with too few, the region's newest films as before fill in (labelled New).
        List<Nuvio.Item> newFilms = none;
        if (films) {
            List<Nuvio.Item> atHome = parseTmdb(res[3], "movie", null);
            newFilms = spotList(atHome, Tr.t(SPOT_HOME), minTenths);
            if (atHome.size() < LocaleCfg.MADE_HERE_MIN) {
                JSONArray more = cachedGet(c, Spot.newFallback(api, k, lang, region, from, to), "results", maxAgeMs);
                List<Nuvio.Item> both = new ArrayList<>(newFilms);
                both.addAll(spotList(parseTmdb(more, "movie", null), Tr.t(SPOT_NEW), minTenths));
                newFilms = Spot.dedupe(both);
            }
        }
        // Films and series take turns: TMDB's TV popularity runs higher and would crowd films out.
        List<Nuvio.Item> freshBase = alternate(newFilms,
                series ? spotList(parseTmdb(res[4], "series", null), Tr.t(SPOT_NEW), minTenths) : none);
        // Popular series must have aired in the last year, so long-finished shows don't fill the slot.
        List<Nuvio.Item> popularBase = alternate(
                films ? spotList(parseTmdb(res[5], "movie", null), Tr.t(SPOT_POPULAR), minTenths) : none,
                series ? spotList(parseTmdb(res[6], "series", null), Tr.t(SPOT_POPULAR), minTenths) : none);
        // Titles made in the content region (none for the US), films and series taking turns.
        String fromLabel = LocaleCfg.fromLabel(region);
        List<Nuvio.Item> localBase = alternate(
                films ? spotList(parseTmdb(res[7], "movie", null), fromLabel, minTenths) : none,
                series ? spotList(parseTmdb(res[8], "series", null), fromLabel, minTenths) : none);
        // Which answer is which, by what was asked (Codex, 21 Dec: by the answers' count, the second country's lists
        // passed for the picked language's and came labelled with the region)
        int[] slot = Spot.madeHereSlots(urls.length, seconds.length);
        // with a picked language: the region's titles in every language, to fill in when it has too few
        List<Nuvio.Item> all = slot[0] < 0 ? null : alternate(
                films ? spotList(parseTmdb(res[slot[0]], "movie", null), fromLabel, minTenths) : none,
                series ? spotList(parseTmdb(res[slot[1]], "series", null), fromLabel, minTenths) : none);
        // the second country's, labelled with its own name
        String secondLabel = slot[2] < 0 ? null : LocaleCfg.fromLabel(second);
        List<Nuvio.Item> secondBase = slot[2] < 0 ? null : alternate(
                films ? spotList(parseTmdb(res[slot[2]], "movie", null), secondLabel, minTenths) : none,
                series ? spotList(parseTmdb(res[slot[3]], "series", null), secondLabel, minTenths) : none);
        localBase = Spot.madeHere(localBase, all);

        synchronized (SPOT_LOCK) {
            synchronized (Profiles.class) {
                if (!ForYou.sameProfile(expectedProfileRev, expectedProfileId, Profiles.revision(c), Profiles.activeId(c))) {
                    return out;
                }
            }
            String batchKey = refreshMin + ":" + batch;
            String savedKey = p.getString("spot_batch_key", "");
            int savedMin = p.getInt("spot_batch_min", 0);
            String savedCur = p.getString("spot_cur_keys", "");
            String savedPrev = p.getString("spot_prev_keys", "");

            boolean sameBatch = batchKey.equals(savedKey);
            String effectivePrevCsv = sameBatch ? savedPrev
                    : (savedMin == refreshMin && !savedCur.isEmpty() ? savedCur : savedPrev);
            java.util.Set<String> prevKeys = Spot.parseKeys(effectivePrevCsv);

            long baseSeed = batch * 1_000_003L + typeMode;
            List<Nuvio.Item> trend = Spot.shuffle(trendBase, baseSeed, prevKeys);
            List<Nuvio.Item> fresh = Spot.shuffle(freshBase, baseSeed + 17L, prevKeys);
            List<Nuvio.Item> popular = Spot.shuffle(popularBase, baseSeed + 31L, prevKeys);
            // each country shuffled on its own, then taking turns, so both show (the second country, 1.9.0)
            List<Nuvio.Item> local = Spot.takeTurns(Spot.shuffle(localBase, baseSeed + 47L, prevKeys),
                    secondBase == null ? null : Spot.shuffle(secondBase, baseSeed + 53L, prevKeys));

            // Mostly trending, with a new and a popular title taking turns in between (and titles made in the
            // region, when there are any); no title twice.
            List<List<Nuvio.Item>> lists = new ArrayList<>();
            lists.add(trend);
            lists.add(fresh);
            lists.add(popular);
            lists.add(local);
            out.addAll(Spot.batch(lists, prevKeys, Spot.SIZE));

            if (!out.isEmpty() && !sameBatch) {
                synchronized (Profiles.class) {
                    if (ForYou.sameProfile(expectedProfileRev, expectedProfileId, Profiles.revision(c), Profiles.activeId(c))) {
                        p.edit()
                                .putString("spot_batch_key", batchKey)
                                .putInt("spot_batch_min", refreshMin)
                                .putString("spot_prev_keys", effectivePrevCsv)
                                .putString("spot_cur_keys", Spot.joinKeys(out, Spot.SIZE))
                                .apply();
                    }
                }
            }
        }
        return out;
    }

    /** Titles with artwork from one list, labelled; the rating floor applies unless it would leave fewer than 3. */
    private static List<Nuvio.Item> spotList(List<Nuvio.Item> items, String label, int minTenths) {
        List<Nuvio.Item> all = new ArrayList<>();
        for (Nuvio.Item it : items) if (!TextUtils.isEmpty(it.poster)) { it.spot = label; all.add(it); }
        if (minTenths <= 0) return all;
        float minVote = minTenths / 10f;
        List<Nuvio.Item> filtered = new ArrayList<>();
        for (Nuvio.Item it : all) if (it.vote >= minVote) filtered.add(it);
        return filtered.size() >= 3 ? filtered : all;
    }

    private static List<Nuvio.Item> alternate(List<Nuvio.Item> a, List<Nuvio.Item> b) {
        return Spot.alternate(a, b);
    }

    private static final int[] GENRE_IDS = {28, 12, 16, 35, 80, 99, 18, 10751, 14, 36, 27, 10402, 9648, 10749, 878, 53, 10752, 37,
            10759, 10762, 10763, 10764, 10765, 10766, 10767, 10768};
    /** TMDB's genres in the order of GENRE_IDS. */
    private static final int[] GENRE_TEXTS = {
            R.string.st_genre_action, R.string.st_genre_adventure, R.string.st_genre_animation, R.string.st_genre_comedy,
            R.string.st_genre_crime, R.string.st_genre_documentary, R.string.st_genre_drama, R.string.st_genre_family,
            R.string.st_genre_fantasy, R.string.st_genre_history, R.string.st_genre_horror, R.string.st_genre_music,
            R.string.st_genre_mystery, R.string.st_genre_romance, R.string.st_genre_scifi, R.string.st_genre_thriller,
            R.string.st_genre_war, R.string.st_genre_western,
            R.string.st_genre_action_adventure, R.string.st_genre_kids, R.string.st_genre_news, R.string.st_genre_reality,
            R.string.st_genre_scifi_fantasy, R.string.st_genre_soap, R.string.st_genre_talk, R.string.st_genre_war_politics};

    /** A genre's name in the TV's language (a title keeps the one it was saved with), or null for one Vesper doesn't know. */
    static String genreName(int id) {
        for (int i = 0; i < GENRE_IDS.length; i++) if (GENRE_IDS[i] == id) return Tr.t(GENRE_TEXTS[i]);
        return null;
    }

    // ---------------------------------------------------------------- public catalog fallback

    private static List<Row> catalogRows(Context c, Service s) {
        List<Row> rows = new ArrayList<>();
        add(rows, Tr.s(R.string.st_row_top_movies), parseCatalog(cachedGet(c, CATALOG + "/catalog/movie/" + s.catalog + ".json", "metas"), "movie", s));
        add(rows, Tr.s(R.string.st_row_top_series), parseCatalog(cachedGet(c, CATALOG + "/catalog/series/" + s.catalog + ".json", "metas"), "series", s));
        return rows;
    }

    private static List<Nuvio.Item> parseCatalog(JSONArray metas, String type, Service s) {
        List<Nuvio.Item> out = new ArrayList<>();
        if (metas == null) return out;
        for (int k = 0; k < metas.length(); k++) {
            JSONObject o = metas.optJSONObject(k);
            if (o == null) continue;
            Nuvio.Item it = new Nuvio.Item();
            it.pkg = U.NUVIO;
            it.type = type;
            it.imdbId = o.optString("imdb_id", o.optString("id"));
            it.title = o.optString("name");
            if (TextUtils.isEmpty(it.title) || TextUtils.isEmpty(it.imdbId)) continue;
            it.desc = o.optString("description", null);
            it.posterTall = o.optString("poster", null);
            it.poster = o.optString("background", null);
            it.thumb = it.poster;
            it.logo = o.optString("logo", null);
            it.year = o.optString("releaseInfo", null);
            if (it.year != null && it.year.length() > 9) it.year = it.year.substring(0, 9);
            String r = o.optString("imdbRating", null);
            if (!TextUtils.isEmpty(r)) it.rating = "IMDb " + r;
            JSONArray g = o.optJSONArray("genres");
            if (g != null && g.length() > 0) {
                StringBuilder sb = new StringBuilder();
                for (int x = 0; x < Math.min(2, g.length()); x++) { if (x > 0) sb.append(", "); sb.append(g.optString(x)); }
                it.genre = sb.toString();
            }
            it.channel = s.name;
            out.add(it);
        }
        return out;
    }

    // ---------------------------------------------------------------- details + trailer

    static final class CastMember {
        final long id;
        final String name, role, photoUrl;
        CastMember(long id, String name, String role, String photoUrl) {
            this.id = id; this.name = name; this.role = role; this.photoUrl = photoUrl;
        }
    }

    static final class Details {
        String overview, runtimeText, credit, voteText, genres, year, trailerKey, imdbId;
        String ageRating; // see Ratings
        /** A film's length in minutes for "done by 23:10" (1.9.2); 0 when it isn't known, for a series, and for a film that isn't out yet. */
        int minutes;
        /** One short note for the metadata line: "At home since 14 Oct", "New episode …", "Ended" (see Dates). */
        String dateNote;
        /** The collection a film belongs to (TMDB's belongs_to_collection), for "More from …"; 0 when none. */
        long collectionId;
        String collectionName;
        long creditId;
        int voteCount;
        final List<CastMember> cast = new ArrayList<>();
        final List<Nuvio.Item> similar = new ArrayList<>();
    }

    static final class PersonDetails {
        long id;
        String name, department, bornLine, biography, photoUrl;
        final List<Nuvio.Item> credits = new ArrayList<>();
    }

    private static String pickYoutubeTrailer(JSONObject vids) {
        if (vids == null) return null;
        JSONArray vr = vids.optJSONArray("results");
        if (vr == null) return null;
        int bestRank = -1;
        String best = null;
        for (int i = 0; i < vr.length(); i++) {
            JSONObject vo = vr.optJSONObject(i);
            if (vo == null || !"YouTube".equalsIgnoreCase(vo.optString("site"))) continue;
            String key = vo.optString("key", "");
            if (TextUtils.isEmpty(key)) continue;
            String type = vo.optString("type", "");
            boolean official = vo.optBoolean("official", false);
            int rank = ("Trailer".equalsIgnoreCase(type) ? 4 : "Teaser".equalsIgnoreCase(type) ? 2 : 1) + (official ? 2 : 0);
            if (rank > bestRank) { bestRank = rank; best = key; }
        }
        return best;
    }

    /** A title's age rating, from what TMDB gives per country. Plain Java, for the host checks. */
    static final class Ratings {
        private Ratings() {}

        /**
         * The rating for {@code region} (a film's cinema release first, then any of its releases there), else the
         * US one; null when neither has one. {@code rows}: {country, rating, release type ("" for a series)}.
         */
        static String pick(List<String[]> rows, String region) {
            String r = region == null || region.isEmpty() ? null : forCountry(rows, region);
            return r != null || "US".equalsIgnoreCase(region) ? r : forCountry(rows, "US");
        }

        private static String forCountry(List<String[]> rows, String country) {
            String any = null;
            for (String[] x : rows) {
                if (x == null || x.length < 3 || !country.equalsIgnoreCase(x[0])) continue;
                String r = x[1] == null ? "" : x[1].trim();
                if (r.isEmpty() || r.length() > 12) continue;
                if ("3".equals(x[2])) return r; // TMDB's type 3: in cinemas
                if (any == null) any = r;
            }
            return any;
        }

        /** As it's shown: an age alone gets a "+" ("12+"), others stay as they are ("PG-13", "TV-MA"). */
        static String shown(String r) {
            if (r == null || r.isEmpty()) return null;
            for (int i = 0; i < r.length(); i++) if (r.charAt(i) < '0' || r.charAt(i) > '9') return r;
            return r + "+";
        }
    }

    /** A film's collection (TMDB's belongs_to_collection) for "More from …" on Details: the other films, in order. */
    static final class Collection {
        String heading;
        final List<Nuvio.Item> films = new ArrayList<>();
        /** Per film: its year or "Announced" when it isn't out yet, else null (the title shows). */
        final List<String> notes = new ArrayList<>();
    }

    /** The collection row's choices, as plain Java for the host checks. */
    static final class Franchise {
        private Franchise() {}

        /** Most films the row shows; a long series keeps its first ones. */
        static final int MAX = 12;

        /**
         * The order the row shows a collection's films in, as indexes into TMDB's parts: every film but the one on
         * screen (and any id given twice), oldest first; films without a date yet come last, in TMDB's order. Empty
         * when there's no other film, so the row stays hidden.
         */
        static List<Integer> order(long[] ids, String[] dates, long currentId) {
            List<Integer> dated = new ArrayList<>(), undated = new ArrayList<>();
            if (ids == null) return dated;
            java.util.Set<Long> seen = new java.util.HashSet<>();
            final java.time.LocalDate[] when = new java.time.LocalDate[ids.length];
            for (int i = 0; i < ids.length; i++) {
                if (ids[i] <= 0 || ids[i] == currentId || !seen.add(ids[i])) continue;
                when[i] = dates == null || i >= dates.length ? null : Dates.parse(dates[i]);
                (when[i] == null ? undated : dated).add(i);
            }
            java.util.Collections.sort(dated, (a, b) -> {
                int c = when[a].compareTo(when[b]);
                return c != 0 ? c : Integer.compare(a, b);
            });
            dated.addAll(undated);
            return dated.size() > MAX ? new ArrayList<>(dated.subList(0, MAX)) : dated;
        }

        /** Under a film that isn't out yet: its year, or "Announced" without a date; null for a released film. */
        static String upcoming(String date, java.time.LocalDate today) {
            java.time.LocalDate d = Dates.parse(date);
            if (d == null) return Tr.s(R.string.st_announced);
            return d.isAfter(today) ? String.valueOf(d.getYear()) : null;
        }

        /** Whether two answers for a collection show the same row (heading, films, their pictures and notes); null is none. */
        static boolean same(Collection a, Collection b) {
            if (a == null || b == null) return a == b;
            if (!java.util.Objects.equals(a.heading, b.heading) || a.films.size() != b.films.size()) return false;
            for (int i = 0; i < a.films.size(); i++) {
                Nuvio.Item x = a.films.get(i), y = b.films.get(i);
                // the picture the tile shows (the tall poster first), not just one of them (1.6.0-beta.5)
                if (x.tmdbId != y.tmdbId || !java.util.Objects.equals(x.title, y.title)
                        || !java.util.Objects.equals(x.tileArt(), y.tileArt())) return false;
            }
            return a.notes.equals(b.notes);
        }

        /** "More from Dune": the collection's name without TMDB's "Collection" ending, cut to fit. */
        static String heading(String collectionName) {
            String n = collectionName == null ? "" : collectionName.trim();
            // TMDB names a collection in the content language: French, Italian, Spanish, Portuguese and Polish put the
            // word after a dash ("Dune - Saga"); only with the dash, so a name like "The Saga" keeps its word.
            String[] ends = {" - Collection", " Collection", " collection", " - Collectie", " Collectie", " - Filmreihe", " Filmreihe",
                    " - Saga", " - Collezione", " - Colecci\u00f3n", " - Cole\u00e7\u00e3o", " - Kolekcja"};
            for (String e : ends) {
                if (n.length() > e.length() && n.endsWith(e)) {
                    n = n.substring(0, n.length() - e.length()).trim();
                    break;
                }
            }
            if (n.isEmpty() || n.matches("(?i)collection|collectie|filmreihe|saga|collezione|colecci\u00f3n|cole\u00e7\u00e3o|kolekcja")) return Tr.s(R.string.st_more_in_series);
            if (n.length() > 28) n = n.substring(0, 27).trim() + "\u2026";
            return Tr.s(R.string.st_more_from, n);
        }
    }

    /**
     * The other films of a film's collection, oldest first, cached a day like other TMDB calls (collections rarely
     * change). Null without a TMDB key, when the call fails, or when the collection has no other film.
     */
    static Collection tmdbCollection(Context c, long collectionId, String name, long currentId) {
        return tmdbCollection(c, collectionId, name, currentId, false);
    }

    /** As above; {@code savedOnly}: only the copy already on the TV, however old (no network), or null. */
    static Collection tmdbCollection(Context c, long collectionId, String name, long currentId, boolean savedOnly) {
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k) || collectionId <= 0) return null;
        String url = "https://api.themoviedb.org/3/collection/" + collectionId + "?api_key=" + k
                + "&language=" + contentLanguage(c);
        JSONObject o = savedOnly ? savedObj(c, url) : cachedObj(c, url, 24 * 3600_000L);
        JSONArray parts = o == null ? null : o.optJSONArray("parts");
        if (parts == null) return null;
        long[] ids = new long[parts.length()];
        String[] dates = new String[parts.length()];
        for (int i = 0; i < parts.length(); i++) {
            JSONObject p = parts.optJSONObject(i);
            ids[i] = p == null ? 0 : p.optLong("id", 0);
            dates[i] = p == null ? "" : p.optString("release_date", "");
        }
        Collection col = new Collection();
        String n = o.optString("name", "");
        col.heading = Franchise.heading(n.isEmpty() ? name : n);
        java.time.LocalDate today = java.time.LocalDate.now();
        for (int i : Franchise.order(ids, dates, currentId)) {
            List<Nuvio.Item> one = parseTmdb(new JSONArray().put(parts.optJSONObject(i)), "movie", null);
            if (one.isEmpty()) continue;
            col.films.add(one.get(0));
            col.notes.add(Franchise.upcoming(dates[i], today));
        }
        return col.films.isEmpty() ? null : col;
    }

    /** Full TMDB details (synopsis, runtime/seasons, credits, YouTube trailer, external IDs, recommendations, age rating) in one cached call. */
    static Details tmdbDetails(Context c, Nuvio.Item it) {
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k) || it == null || it.tmdbId <= 0) return null;
        boolean series = "series".equals(it.type);
        String lang = contentLanguage(c);
        String url = "https://api.themoviedb.org/3/" + (series ? "tv" : "movie") + "/" + it.tmdbId
                + "?api_key=" + k + "&language=" + lang
                + "&include_video_language=" + LocaleCfg.logoLanguages(lang)
                + "&append_to_response=credits,videos,recommendations,external_ids," + (series ? "content_ratings" : "release_dates");
        JSONObject o = cachedObj(c, url);
        if (o == null) return null;
        Details d = new Details();
        List<String[]> ratings = new ArrayList<>();
        List<String[]> releases = new ArrayList<>(); // {country, release type, date}, for Dates.film
        JSONObject rel = o.optJSONObject(series ? "content_ratings" : "release_dates");
        JSONArray byCountry = rel == null ? null : rel.optJSONArray("results");
        if (byCountry != null) for (int i = 0; i < byCountry.length(); i++) {
            JSONObject x = byCountry.optJSONObject(i);
            if (x == null) continue;
            String cc = x.optString("iso_3166_1", "");
            if (series) {
                ratings.add(new String[] {cc, x.optString("rating", ""), ""});
                continue;
            }
            JSONArray dates = x.optJSONArray("release_dates");
            if (dates != null) for (int j = 0; j < dates.length(); j++) {
                JSONObject y = dates.optJSONObject(j);
                if (y == null) continue;
                ratings.add(new String[] {cc, y.optString("certification", ""), String.valueOf(y.optInt("type", 0))});
                releases.add(new String[] {cc, String.valueOf(y.optInt("type", 0)), y.optString("release_date", "")});
            }
        }
        d.ageRating = Ratings.shown(Ratings.pick(ratings, contentRegion(c)));
        java.time.LocalDate today = java.time.LocalDate.now();
        if (series) {
            JSONObject next = o.optJSONObject("next_episode_to_air"), last = o.optJSONObject("last_episode_to_air");
            d.dateNote = Dates.series(o.optString("status", ""), o.optString("first_air_date", ""),
                    next == null ? null : next.optString("air_date", ""), next == null ? 0 : next.optInt("season_number", 0),
                    next == null ? 0 : next.optInt("episode_number", 0),
                    last == null ? null : last.optString("air_date", ""), last == null ? 0 : last.optInt("season_number", 0),
                    last == null ? 0 : last.optInt("episode_number", 0), today);
        } else {
            d.dateNote = Dates.film(releases, contentRegion(c), today);
            JSONObject coll = o.optJSONObject("belongs_to_collection");
            if (coll != null && coll.optLong("id", 0) > 0) {
                d.collectionId = coll.optLong("id", 0);
                d.collectionName = coll.optString("name", "");
            }
        }
        d.overview = o.optString("overview", "");
        JSONObject ext = o.optJSONObject("external_ids");
        String extImdb = ext == null ? "" : ext.optString("imdb_id", "");
        if (extImdb.startsWith("tt")) d.imdbId = extImdb;
        else if (o.optString("imdb_id", "").startsWith("tt")) d.imdbId = o.optString("imdb_id", "");
        if (d.imdbId != null && !it.guess()) it.imdbId = d.imdbId; // a namesake's never replaces the title's own
        String date = o.optString(series ? "first_air_date" : "release_date", "");
        d.year = date.length() >= 4 ? date.substring(0, 4) : it.year;
        double v = o.optDouble("vote_average", it.vote);
        d.voteCount = o.optInt("vote_count", 0);
        if (v > 0) d.voteText = "\u2605 " + String.format(java.util.Locale.ROOT, "%.1f", v);
        if (series) {
            int seasons = o.optInt("number_of_seasons", 0);
            int eps = o.optInt("number_of_episodes", 0);
            if (seasons > 0) {
                d.runtimeText = Tr.n(R.plurals.st_seasons, seasons)
                        + (eps > 0 ? " \u00b7 " + Tr.n(R.plurals.st_episodes, eps) : "");
            }
            JSONArray cb = o.optJSONArray("created_by");
            if (cb != null && cb.length() > 0) {
                JSONObject c0 = cb.optJSONObject(0);
                if (c0 != null) {
                    d.credit = c0.optString("name", "");
                    d.creditId = c0.optLong("id", 0);
                }
            }
        } else {
            int mins = o.optInt("runtime", 0);
            if (mins > 0 && Dates.isOut(date, today)) d.minutes = mins;
            if (mins > 0) d.runtimeText = mins >= 60 ? Tr.s(R.string.st_runtime_hm, mins / 60, mins % 60) : Tr.s(R.string.st_runtime_m, mins);
        }
        JSONArray ga = o.optJSONArray("genres");
        if (ga != null && ga.length() > 0) {
            List<String> gs = new ArrayList<>();
            for (int i = 0; i < Math.min(3, ga.length()); i++) {
                JSONObject g = ga.optJSONObject(i);
                String gn = g == null ? "" : g.optString("name", "");
                if (!TextUtils.isEmpty(gn)) gs.add(gn);
            }
            if (!gs.isEmpty()) d.genres = TextUtils.join(", ", gs);
        }
        JSONObject credits = o.optJSONObject("credits");
        if (credits != null) {
            if (TextUtils.isEmpty(d.credit)) {
                JSONArray crew = credits.optJSONArray("crew");
                if (crew != null) {
                    for (int i = 0; i < crew.length(); i++) {
                        JSONObject m = crew.optJSONObject(i);
                        if (m != null && "Director".equals(m.optString("job"))) {
                            d.credit = m.optString("name", "");
                            d.creditId = m.optLong("id", 0);
                            break;
                        }
                    }
                }
            }
            JSONArray cast = credits.optJSONArray("cast");
            if (cast != null) {
                for (int i = 0; i < Math.min(5, cast.length()); i++) {
                    JSONObject m = cast.optJSONObject(i);
                    if (m == null) continue;
                    String nm = m.optString("name", "");
                    if (TextUtils.isEmpty(nm)) continue;
                    long pid = m.optLong("id", 0);
                    String ch = m.optString("character", "");
                    String pp = m.optString("profile_path", "");
                    String photo = !TextUtils.isEmpty(pp) && !"null".equals(pp) ? "https://image.tmdb.org/t/p/w185" + pp : null;
                    d.cast.add(new CastMember(pid, nm, ch, photo));
                }
            }
        }
        d.trailerKey = pickYoutubeTrailer(o.optJSONObject("videos"));
        // English fallback when a non-English TMDB entry lacks a translated synopsis or trailer.
        if (!LocaleCfg.isEnglish(lang) && (TextUtils.isEmpty(d.overview) || TextUtils.isEmpty(d.trailerKey))) {
            JSONObject en = cachedObj(c, "https://api.themoviedb.org/3/" + (series ? "tv" : "movie") + "/" + it.tmdbId
                    + "?api_key=" + k + "&language=en-US&append_to_response=videos");
            if (en != null) {
                if (TextUtils.isEmpty(d.overview)) d.overview = en.optString("overview", "");
                if (TextUtils.isEmpty(d.trailerKey)) d.trailerKey = pickYoutubeTrailer(en.optJSONObject("videos"));
            }
        }
        if (TextUtils.isEmpty(d.overview)) d.overview = it.desc;
        JSONObject recs = o.optJSONObject("recommendations");
        if (recs != null) {
            List<Nuvio.Item> parsed = parseTmdb(recs.optJSONArray("results"), series ? "series" : "movie", null);
            for (Nuvio.Item r : parsed) {
                if (d.similar.size() >= 5) break;
                if (!TextUtils.isEmpty(r.posterTall) || !TextUtils.isEmpty(r.poster)) d.similar.add(r);
            }
        }
        return d;
    }

    /** Actor or Director biography + sorted Known-For filmography in one cached TMDB call. */
    static PersonDetails tmdbPerson(Context c, long personId) {
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k) || personId <= 0) return null;
        String lang = contentLanguage(c);
        String url = "https://api.themoviedb.org/3/person/" + personId
                + "?api_key=" + k + "&language=" + lang + "&append_to_response=combined_credits";
        JSONObject o = cachedObj(c, url);
        if (o == null) return null;
        PersonDetails p = new PersonDetails();
        p.id = personId;
        p.name = o.optString("name", "");
        p.department = o.optString("known_for_department", "");
        p.biography = o.optString("biography", "");
        if (!LocaleCfg.isEnglish(lang) && TextUtils.isEmpty(p.biography)) {
            JSONObject en = cachedObj(c, "https://api.themoviedb.org/3/person/" + personId + "?api_key=" + k + "&language=en-US");
            if (en != null) p.biography = en.optString("biography", "");
        }
        String pp = o.optString("profile_path", "");
        if (!TextUtils.isEmpty(pp) && !"null".equals(pp)) p.photoUrl = "https://image.tmdb.org/t/p/w185" + pp;

        List<String> born = new ArrayList<>();
        String bd = o.optString("birthday", "");
        if (bd.length() >= 4) born.add(Tr.s(R.string.st_born, bd.substring(0, 4)));
        String pob = o.optString("place_of_birth", "");
        if (!TextUtils.isEmpty(pob) && !"null".equals(pob)) born.add(pob);
        p.bornLine = TextUtils.join(" \u00b7 ", born);

        JSONObject cc = o.optJSONObject("combined_credits");
        if (cc != null) {
            // Collect cast + Director/Creator/Writer crew entries, rank by popularity & votes, deduplicate
            List<JSONObject> pool = new ArrayList<>();
            Set<String> directedKeys = new HashSet<>();
            boolean preferCrew = "Directing".equalsIgnoreCase(p.department) || "Writing".equalsIgnoreCase(p.department)
                    || "Creator".equalsIgnoreCase(p.department);
            JSONArray cast = cc.optJSONArray("cast");
            JSONArray crew = cc.optJSONArray("crew");
            if (crew != null) {
                for (int i = 0; i < crew.length(); i++) {
                    JSONObject co = crew.optJSONObject(i);
                    if (co == null) continue;
                    String job = co.optString("job", "");
                    String mt = co.optString("media_type", "");
                    long tid = co.optLong("id", 0);
                    if (("Director".equals(job) || "Creator".equals(job)) && tid > 0) {
                        directedKeys.add(mt + ":" + tid);
                    }
                    if (preferCrew) {
                        if ("Director".equals(job) || "Creator".equals(job) || "Executive Producer".equals(job)
                                || "Screenplay".equals(job) || "Writer".equals(job)) pool.add(co);
                    } else if ("Director".equals(job) || "Creator".equals(job)) {
                        pool.add(co);
                    }
                }
            }
            if (cast != null) {
                for (int i = 0; i < cast.length(); i++) {
                    JSONObject co = cast.optJSONObject(i);
                    if (co != null) pool.add(co);
                }
            }
            java.util.Collections.sort(pool, (a, b) -> {
                double sa = a.optDouble("popularity", 0) + Math.min(200, a.optInt("vote_count", 0)) * 0.15;
                double sb = b.optDouble("popularity", 0) + Math.min(200, b.optInt("vote_count", 0)) * 0.15;
                return Double.compare(sb, sa);
            });
            Set<String> seen = new HashSet<>();
            for (JSONObject co : pool) {
                if (p.credits.size() >= 30) break;
                String mt = co.optString("media_type", "");
                if (!"movie".equals(mt) && !"tv".equals(mt)) continue;
                // Skip talk shows & news appearances (genre 10767 = Talk, 10763 = News)
                JSONArray gi = co.optJSONArray("genre_ids");
                boolean skip = false;
                if (gi != null) for (int g = 0; g < gi.length(); g++) {
                    int gid = gi.optInt(g);
                    if (gid == 10767 || gid == 10763) { skip = true; break; }
                }
                if (skip) continue;
                long tid = co.optLong("id", 0);
                String key = mt + ":" + tid;
                if (tid <= 0 || !seen.add(key)) continue;
                String ps = co.optString("poster_path", "");
                String bdp = co.optString("backdrop_path", "");
                if ((TextUtils.isEmpty(ps) || "null".equals(ps)) && (TextUtils.isEmpty(bdp) || "null".equals(bdp))) continue;

                Nuvio.Item it = new Nuvio.Item();
                it.pkg = U.NUVIO;
                it.type = "tv".equals(mt) ? "series" : "movie";
                it.tmdbId = tid;
                it.imdbId = "tmdb:" + tid;
                it.directed = directedKeys.contains(key);
                it.title = co.optString("movie".equals(mt) ? "title" : "name", "");
                if (TextUtils.isEmpty(it.title)) continue;
                it.desc = co.optString("overview", null);
                if (!TextUtils.isEmpty(bdp) && !"null".equals(bdp)) {
                    it.poster = "https://image.tmdb.org/t/p/original" + bdp;
                    it.thumb = "https://image.tmdb.org/t/p/w780" + bdp;
                }
                if (!TextUtils.isEmpty(ps) && !"null".equals(ps)) it.posterTall = "https://image.tmdb.org/t/p/w342" + ps;
                String dt = co.optString("movie".equals(mt) ? "release_date" : "first_air_date", "");
                if (dt.length() >= 4) it.year = dt.substring(0, 4);
                double vv = co.optDouble("vote_average", 0);
                if (vv > 0 && co.optInt("vote_count", 0) >= 20) {
                    it.vote = (float) vv;
                    it.rating = "\u2605 " + String.format(java.util.Locale.ROOT, "%.1f", vv);
                }
                String ch = co.optString("character", "");
                if (TextUtils.isEmpty(ch)) ch = co.optString("job", "");
                it.channel = ch;
                p.credits.add(it);
            }
        }
        return p;
    }

    static final class SearchResults {
        final List<Nuvio.Item> titles = new ArrayList<>();
        final List<CastMember> people = new ArrayList<>();
    }

    private static final android.util.LruCache<String, SearchResults> searchMem = new android.util.LruCache<>(24);

    /** TMDB multi-search across movies, series, and people (in-memory cached so partial prefixes don't litter disk). */
    static SearchResults searchMulti(Context c, String query) {
        SearchResults out = new SearchResults();
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k) || TextUtils.isEmpty(query) || query.trim().length() < 2) return out;
        String qKey = query.trim().toLowerCase(java.util.Locale.ROOT);
        String lang = contentLanguage(c);
        String cacheKey = lang + ":" + qKey;
        SearchResults hit = searchMem.get(cacheKey);
        if (hit != null) return hit;
        String url = "https://api.themoviedb.org/3/search/multi?api_key=" + k + "&language=" + lang
                + "&include_adult=false&query=" + Uri.encode(query.trim());
        JSONArray res = null;
        try {
            String body = get(url);
            if (body != null) res = new JSONObject(body).optJSONArray("results");
        } catch (Throwable ignored) {}
        if (res == null) return out;
        final List<double[]> peopleRank = new ArrayList<>(); // {popularity, index in out.people, 1 = searched by full name}
        for (int i = 0; i < res.length(); i++) {
            JSONObject o = res.optJSONObject(i);
            if (o == null) continue;
            String mt = o.optString("media_type", "");
            if ("person".equals(mt)) {
                long pid = o.optLong("id", 0);
                String nm = o.optString("name", "");
                if (pid <= 0 || TextUtils.isEmpty(nm)) continue;
                String dept = o.optString("known_for_department", "");
                String pp = o.optString("profile_path", "");
                String photo = !TextUtils.isEmpty(pp) && !"null".equals(pp) ? "https://image.tmdb.org/t/p/w185" + pp : null;
                if (!worthShowingPerson(o, nm, dept, photo, qKey)) continue;
                boolean exact = fullNameSearch(nm, qKey);
                peopleRank.add(new double[] {o.optDouble("popularity", 0), out.people.size(), exact ? 1 : 0});
                out.people.add(new CastMember(pid, nm, dept, photo));
            } else if ("movie".equals(mt) || "tv".equals(mt)) {
                if (out.titles.size() >= 12) continue;
                long tid = o.optLong("id", 0);
                String title = o.optString("movie".equals(mt) ? "title" : "name", "");
                if (tid <= 0 || TextUtils.isEmpty(title)) continue;
                String ps = o.optString("poster_path", "");
                String bd = o.optString("backdrop_path", "");
                if ((TextUtils.isEmpty(ps) || "null".equals(ps)) && (TextUtils.isEmpty(bd) || "null".equals(bd))) continue;
                Nuvio.Item it = new Nuvio.Item();
                it.pkg = U.NUVIO;
                it.type = "tv".equals(mt) ? "series" : "movie";
                it.tmdbId = tid;
                it.imdbId = "tmdb:" + tid;
                it.title = title;
                it.origTitle = o.optString("movie".equals(mt) ? "original_title" : "original_name", null);
                it.desc = o.optString("overview", null);
                if (!TextUtils.isEmpty(bd) && !"null".equals(bd)) {
                    it.poster = "https://image.tmdb.org/t/p/original" + bd;
                    it.thumb = "https://image.tmdb.org/t/p/w780" + bd;
                }
                if (!TextUtils.isEmpty(ps) && !"null".equals(ps)) it.posterTall = "https://image.tmdb.org/t/p/w342" + ps;
                String dt = o.optString("movie".equals(mt) ? "release_date" : "first_air_date", "");
                if (dt.length() >= 4) it.year = dt.substring(0, 4);
                double vv = o.optDouble("vote_average", 0);
                if (vv > 0 && o.optInt("vote_count", 0) >= 15) {
                    it.vote = (float) vv;
                    it.rating = "\u2605 " + String.format(java.util.Locale.ROOT, "%.1f", vv);
                }
                JSONArray gi = o.optJSONArray("genre_ids");
                if (gi != null) {
                    List<String> gs = new ArrayList<>();
                    for (int g = 0; g < gi.length() && gs.size() < 2; g++) {
                        String gn = genreName(gi.optInt(g));
                        if (gn != null) gs.add(gn);
                    }
                    if (!gs.isEmpty()) it.genre = TextUtils.join(", ", gs);
                }
                out.titles.add(it);
            }
        }
        // Best-known first, at most 8, and namesakes far less known than the best match left out
        // ("villeneuve" shows Denis Villeneuve, not fifteen other Villeneuves).
        java.util.Collections.sort(peopleRank, (a, b) -> Double.compare(b[0], a[0]));
        double top = peopleRank.isEmpty() ? 0 : peopleRank.get(0)[0];
        List<CastMember> ranked = new ArrayList<>();
        for (int i = 0; i < peopleRank.size() && ranked.size() < 8; i++) {
            double[] r = peopleRank.get(i);
            if (r[2] == 0 && r[0] < top * 0.15) continue;
            ranked.add(out.people.get((int) r[1]));
        }
        out.people.clear();
        out.people.addAll(ranked);
        searchMem.put(cacheKey, out);
        return out;
    }

    /** The search is this person's full name (two words or more; a single word is just as likely a title). */
    static boolean fullNameSearch(String name, String query) {
        return query.indexOf(' ') > 0 && name.trim().toLowerCase(java.util.Locale.ROOT).equals(query);
    }

    /** Actors and directors people would look for: someone searched by full name always shows; otherwise only
     *  on-screen or behind-the-camera people with a photo, known for something, and not entirely obscure. */
    static boolean worthShowingPerson(JSONObject o, String name, String dept, String photo, String query) {
        if (fullNameSearch(name, query)) return true;
        if (photo == null) return false;
        if (!("Acting".equals(dept) || "Directing".equals(dept) || "Writing".equals(dept) || "Creator".equals(dept))) return false;
        JSONArray known = o.optJSONArray("known_for");
        if (known == null || known.length() == 0) return false;
        return o.optDouble("popularity", 0) >= 0.3; // TMDB: stars score 5-15, known local actors ~0.5, namesakes ~0.1
    }

    /**
     * Ensures a title has a TMDB id and type before Details opens or a player gets it. An id that's only found by name
     * stays marked as a guess ({@link Nuvio.Item#guessed}).
     */
    static void resolveTmdb(Context c, Nuvio.Item it) {
        if (it == null || it.tmdbId > 0) return;
        if (it.matchId > 0 && !it.doubtful()) { // a guess next to an exact id: that id gets another try first
            useMatch(it);
            return;
        }
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k) || TextUtils.isEmpty(it.title)) return;
        boolean episode = it.numbered || (!TextUtils.isEmpty(it.episode) && it.episode.matches("^S\\d+ E\\d+.*"));
        // an episode is a series; otherwise the item's own type (an add-on list says film or series) goes first
        boolean series = episode || "series".equals(it.type);
        JSONObject o = null;
        if (!TextUtils.isEmpty(it.imdbId) && it.imdbId.matches("tt\\d+")) {
            // An IMDb id (a title from a Stremio add-on list) finds the exact title; a search by name can pick a namesake.
            JSONObject f = cachedObj(c, "https://api.themoviedb.org/3/find/" + it.imdbId + "?api_key=" + k + "&external_source=imdb_id");
            boolean tv = "series".equals(it.type);
            JSONArray want = f == null ? null : f.optJSONArray(tv ? "tv_results" : "movie_results");
            JSONArray other = f == null ? null : f.optJSONArray(tv ? "movie_results" : "tv_results");
            if (want != null && want.length() > 0 && want.optJSONObject(0) != null) {
                o = want.optJSONObject(0);
                series = tv;
            } else if (other != null && other.length() > 0 && other.optJSONObject(0) != null) {
                o = other.optJSONObject(0);
                series = !tv;
            }
            if (o != null && o.optLong("id", 0) <= 0) o = null;
        }
        final boolean byName = o == null;
        if (byName && it.matchId > 0) {
            useMatch(it);
            return;
        }
        if (byName) {
            String base = "https://api.themoviedb.org/3/search/";
            JSONArray r = cachedGet(c, base + (series ? "tv" : "movie") + "?api_key=" + k + "&query=" + Uri.encode(it.title), "results");
            if ((r == null || r.length() == 0) && !episode) {
                // nothing by that name: try the other kind
                JSONArray other = cachedGet(c, base + (series ? "movie" : "tv") + "?api_key=" + k + "&query=" + Uri.encode(it.title), "results");
                if (other != null && other.length() > 0) {
                    r = other;
                    series = !series;
                }
            }
            o = r == null ? null : r.optJSONObject(0);
        }
        if (o == null) return;
        it.tmdbId = o.optLong("id", 0);
        it.matchId = it.tmdbId;
        it.matchType = series ? "tv" : "movie";
        it.type = series ? "series" : "movie";
        it.guessed = byName;
        if (TextUtils.isEmpty(it.imdbId) && it.tmdbId > 0) it.imdbId = "tmdb:" + it.tmdbId;
        if (!it.doubtful()) Art.fill(it, o.optString("backdrop_path", null), o.optString("poster_path", null));
    }

    /** Takes the TMDB id found earlier, with the kind TMDB knows it as, whatever its row said: an id of one kind looked up as the other is another title. */
    private static void useMatch(Nuvio.Item it) {
        it.tmdbId = it.matchId;
        if ("tv".equals(it.matchType) || "movie".equals(it.matchType)) it.type = "tv".equals(it.matchType) ? "series" : "movie";
        else if (TextUtils.isEmpty(it.type)) it.type = "movie";
    }

    /**
     * TMDB's pictures for a title whose TMDB id is known but that has none (or not all) of its own: an add-on title
     * whose own pictures can't be saved, say. By the title's own type (TMDB's film and series ids overlap). Network:
     * on a background thread.
     */
    static void fillTmdbArt(Context c, Nuvio.Item it) {
        if (it == null || it.linkId() <= 0 || !Art.missing(it)) return;
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k)) return;
        boolean tv = !TextUtils.isEmpty(it.type) ? "series".equals(it.type) : "tv".equals(it.matchType);
        JSONObject o = cachedObj(c, "https://api.themoviedb.org/3/" + (tv ? "tv/" : "movie/") + it.tmdbId + "?api_key=" + k);
        if (o != null) Art.fill(it, o.optString("backdrop_path", null), o.optString("poster_path", null));
    }

    /** Filling in TMDB's pictures; plain Java, so it's checked on the host JVM without Streaming's own setup. */
    static final class Art {
        static final String BACKDROP = "https://image.tmdb.org/t/p/original", POSTER = "https://image.tmdb.org/t/p/w342";

        /** TMDB's backdrop at its full size (Img.sized asks for what the TV needs); null when there's none. */
        static String backdrop(String path) {
            return usable(path) ? BACKDROP + path : null;
        }

        /** Puts TMDB's backdrop and poster in where the title has none; true when it added any. */
        static boolean fill(Nuvio.Item it, String backdropPath, String posterPath) {
            boolean added = false;
            if (empty(it.poster) && usable(backdropPath)) { it.poster = BACKDROP + backdropPath; added = true; }
            if (empty(it.posterTall) && usable(posterPath)) { it.posterTall = POSTER + posterPath; added = true; }
            return added;
        }

        static boolean missing(Nuvio.Item it) {
            return empty(it.poster) || empty(it.posterTall);
        }

        private static boolean empty(String s) {
            return s == null || s.isEmpty();
        }

        /** A TMDB picture path ("/abc.jpg"); TMDB sends null (read as "null") when there's none. */
        private static boolean usable(String path) {
            return path != null && path.startsWith("/") && path.length() > 1;
        }
    }

    /**
     * Opens a YouTube trailer in the first app that takes it (see {@link Trailer}). Says so with a short message when
     * no app on the TV can, instead of doing nothing.
     */
    static boolean openTrailer(Context c, String youtubeKey) {
        OPENING.drop(); // the trailer now, not the film that was still being looked up (1.9.2)
        android.content.pm.PackageManager pm = c.getPackageManager();
        Set<String> installed = new HashSet<>();
        for (String pkg : Trailer.APPS) if (U.isInstalled(pm, pkg)) installed.add(pkg);
        for (Trailer.Try t : Trailer.tries(youtubeKey, installed)) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(t.uri));
            if (t.pkg != null) i.setPackage(t.pkg);
            i.putExtra(Trailer.FINISH_ON_ENDED, true);
            if (Apps.start(c, i)) return true;
        }
        android.widget.Toast.makeText(c.getApplicationContext(), Tr.s(R.string.st_no_trailer_app), android.widget.Toast.LENGTH_SHORT).show();
        return false;
    }

    /** Which app gets a trailer, and with which link. Plain Java, so the host tests can run it. */
    static final class Trailer {
        private Trailer() {}

        /**
         * Asks the player to close when the trailer is done, so Back from it is Vesper again (1.9.0, asked on Reddit).
         * Without it YouTube for Android TV went to its own menu on Back, then its side menu, then its sign-in screen
         * (seen on the Shield); with it, one Back was Vesper. SmartTube went back to Vesper either way; an app that
         * doesn't know it ignores it. YouTube for Fire TV not tried.
         */
        static final String FINISH_ON_ENDED = "finish_on_ended";

        /**
         * YouTube players, in the order a trailer tries them: SmartTube (its current, F-Droid and older package
         * names), TizenTube Cobalt, then YouTube for Android TV / Google TV and YouTube for Fire TV.
         */
        static final String[] APPS = {
                "org.smarttube.stable", "org.smarttube.beta", "app.smarttube.fdroid",
                "com.teamsmart.videomanager.tv", "com.liskovsoft.smarttubetv.beta", "com.liskovsoft.smarttubetv2.beta",
                "com.liskovsoft.smarttubetv",
                "io.gh.reisxd.tizentube.cobalt",
                "com.google.android.youtube.tv", "com.amazon.firetv.youtube"};

        /** One attempt: a link, for one app ({@code pkg}) or for whichever app the TV picks (null). */
        static final class Try {
            final String pkg, uri;

            Try(String pkg, String uri) {
                this.pkg = pkg;
                this.uri = uri;
            }
        }

        /**
         * The attempts for {@code key}, in order: each installed player with the web link, then with the YouTube app
         * link ({@code vnd.youtube:}); then either link for any app on the TV. None for a key that isn't a YouTube
         * id (from TMDB, but checked: it goes into a link).
         */
        static List<Try> tries(String key, Set<String> installed) {
            List<Try> out = new ArrayList<>();
            if (!validKey(key)) return out;
            String web = "https://www.youtube.com/watch?v=" + key, app = "vnd.youtube:" + key;
            for (String pkg : APPS) {
                if (installed == null || !installed.contains(pkg)) continue;
                out.add(new Try(pkg, web));
                out.add(new Try(pkg, app));
            }
            out.add(new Try(null, app));
            out.add(new Try(null, web));
            return out;
        }

        static boolean validKey(String key) {
            if (key == null || key.isEmpty() || key.length() > 64) return false;
            for (int i = 0; i < key.length(); i++) {
                char ch = key.charAt(i);
                boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9') || ch == '_' || ch == '-';
                if (!ok) return false;
            }
            return true;
        }
    }

    // ---------------------------------------------------------------- open in player (Nuvio forks, Stremio, VesperTV)

    /** Open in <player>: a film goes straight to its list of streams where that's known to work (1.9.2, {@link Streams}). */
    static boolean open(Context c, Nuvio.Item it) {
        return openIn(c, it, U.playerPkg(c), true);
    }

    /** What to say when a title didn't open, so pressing Open never just does nothing. Plain Java. */
    static final class NotOpened {
        /**
         * Null when a player app was needed and the TV has none: then the message says which to install. Otherwise
         * the name of what couldn't be opened: the app's, or the title's when the app's name isn't known.
         */
        static String name(boolean player, boolean anyPlayer, String app, String title) {
            if (player && !anyPlayer) return null;
            if (app != null && !app.trim().isEmpty()) return app.trim();
            return title == null ? "" : title.trim();
        }
    }

    /** Nuvio, Stremio, VesperTV, or the app picked as the player: an app a title's page opens in. */
    private static boolean isPlayer(Context c, String pkg) {
        return U.isNuvioPkg(pkg) || U.isStremioPkg(pkg) || U.VESPERTV.equals(pkg) || (pkg != null && pkg.equals(U.playerPkg(c)));
    }

    /** Opens an app for {@code title}, or says why it didn't open. */
    static boolean openApp(Context c, String pkg, String title) {
        OPENING.drop();
        if (Apps.launchPackage(c, pkg)) return true;
        sayNotOpened(c, pkg, title);
        return false;
    }

    private static void sayNotOpened(Context c, String pkg, String title) {
        boolean player = isPlayer(c, pkg);
        String app = player || U.isInstalled(c.getPackageManager(), pkg) ? U.playerLabel(c, pkg) : null;
        String name = NotOpened.name(player, !U.installedPlayerPkgs(c).isEmpty(), app, title);
        android.widget.Toast.makeText(c.getApplicationContext(),
                name == null ? Tr.s(R.string.st_no_player) : Tr.s(R.string.ap_open_failed, name),
                android.widget.Toast.LENGTH_LONG).show();
    }

    /** Opens a title's page in a specific player package (Nuvio fork, Stremio or VesperTV). Says so when it can't. */
    static boolean openIn(Context c, Nuvio.Item it, String pkg) {
        return openIn(c, it, pkg, false);
    }

    /** What's on its way to a player: the last Open only (1.9.2). */
    private static final Opening OPENING = new Opening(new Opening.Time() {
        @Override public void later(Runnable r, long ms) { U.MAIN.postDelayed(r, ms); }
        @Override public void aside(Runnable r) { U.IO.execute(r); }
    });

    /** Back, Home, another title, or this screen isn't in front any more: what's still being looked up opens nothing. */
    static void dropOpening() { OPENING.drop(); }

    private static boolean openIn(Context c, Nuvio.Item it, String pkg, boolean streams) {
        if (it == null) return false;
        final String target = TextUtils.isEmpty(pkg) ? U.playerPkg(c) : pkg;
        // Two films can share a name, so the ids count too.
        final String what = target + "|" + streams + "|" + it.type + "|" + it.tmdbId + "|" + it.imdbId + "|" + it.key();
        if (OPENING.waitsFor(what)) return true; // OK on it again while it's looked up
        OPENING.drop(); // this one now, not the one before
        // No player on the TV at all: say so now, before looking the title up and "Opening in Nuvio…".
        if (isPlayer(c, target) && !U.isInstalled(c.getPackageManager(), target) && U.installedPlayerPkgs(c).isEmpty()) {
            sayNotOpened(c, target, it.title);
            return false;
        }
        // Populate discovered Nuvio/Stremio sets on cold start if a saved custom fork package isn't a known prefix.
        if (!U.isNuvioPkg(target) && !U.isStremioPkg(target)) U.installedPlayerPkgs(c);
        final Context app = c.getApplicationContext();
        if (U.isStremioPkg(target)) {
            if (!TextUtils.isEmpty(it.imdbId) && it.imdbId.startsWith("tt")) {
                goes(c, it, target);
                return launchStremio(c, target, it.type, it.imdbId, it.title);
            }
            // Its IMDb id from TMDB first, when launching directly (e.g. long-press).
            lookUp(app, it, target, what, 0, 0, () -> {
                if (it.tmdbId <= 0) resolveTmdb(app, it);
                return resolveImdbId(app, it);
            }, imdb -> {
                if (!TextUtils.isEmpty(imdb)) launchStremio(app, target, it.type, imdb, it.title);
                else openApp(app, target, it.title);
            });
            return true;
        }
        if (!U.isNuvioPkg(target) && !U.VESPERTV.equals(target)) {
            goes(c, it, target);
            return openApp(c, target, it.title);
        }
        final boolean vesperTv = U.VESPERTV.equals(target);
        if (vesperTv ? LocaleCfg.missesAnId(it.imdbId, it.linkId()) : it.tmdbId <= 0 && TextUtils.isEmpty(it.imdbId)) {
            // Known only by name (a title from a Stremio add-on list with the add-on's own id): find it on TMDB first.
            // VesperTV finds a title by its IMDb id in add-ons and by its TMDB id in playlists, so it gets both.
            lookUp(app, it, target, what, 0, 0, () -> {
                if (vesperTv && it.tmdbId <= 0) it.tmdbId = Addons.tmdbOf(it.imdbId);
                resolveTmdb(app, it);
                return vesperTv ? resolveImdbId(app, it) : null;
            }, imdb -> {
                if (vesperTv || it.tmdbId > 0) launchTitle(app, it, target, imdb);
                else openApp(app, target, it.title);
            });
            return true;
        }
        final boolean toStreams = streams && toStreams(c, it, target);
        if (toStreams && !Streams.now(it)) {
            lookUp(app, it, target, what, STREAMS_SAY_MS, STREAMS_LOOKUP_MS, () -> resolveImdbId(app, it), imdb -> {
                if (imdb == null || !startStreams(app, it.title, target, imdb)) launchTitle(app, it, target, null);
            });
            return true;
        }
        goes(c, it, target);
        return toStreams && startStreams(c, it.title, target, it.imdbId) || launchTitle(c, it, target, null);
    }

    /** It really goes to the player now: this profile's in Continue watching, and in Recently opened. */
    private static void goes(Context c, Nuvio.Item it, String target) {
        Profiles.claimCwOnOpen(c, it);
        if (isPlayer(c, target)) Opened.note(c, it);
    }

    /** Looks {@code it} up, then opens it, unless you went on to something else meanwhile. "Opening in…" after {@code sayMs}. */
    private static void lookUp(Context app, Nuvio.Item it, String target, String what, long sayMs, long mostMs, Opening.Lookup lookup, Opening.Open open) {
        OPENING.after(what, lookup, () -> android.widget.Toast.makeText(app, Tr.s(R.string.st_opening_in, U.playerLabel(app, target)),
                android.widget.Toast.LENGTH_SHORT).show(), sayMs, mostMs, found -> {
            goes(app, it, target);
            open.with(found);
        });
    }

    /** When a film goes straight to its list of streams (1.9.2). Plain Java. */
    static final class Streams {
        /**
         * The apps with a page of streams Vesper can open, each from the version it was tried on (a TV, 22 December 2026).
         * An app that doesn't know the way in opens its home page instead, and nothing says so: never add one untried.
         */
        private static final String[][] TO_STREAMS = {{"com.nuvio.tv", "1.1.1"}, {"com.nuvio.tv.test", "1.2.0-arc.6"}};

        static boolean takes(String pkg, String version) {
            for (String[] a : TO_STREAMS) if (a[0].equals(pkg)) return version != null && !version.isEmpty() && !olderThan(version, a[1]);
            return false;
        }

        /** As versions go, and two test builds of one version by the numbers after the dash: arc.5, arc.6, arc.6.1, arc.9.3, arc.10. */
        static boolean olderThan(String version, String min) {
            if (Updater.Meta.isNewerVersion(version, min)) return true;
            if (Updater.Meta.isNewerVersion(min, version) || version.indexOf('-') < 0 || min.indexOf('-') < 0) return false;
            String[] a = build(version), b = build(min);
            for (int i = 0; i < Math.max(a.length, b.length); i++) {
                long va = number(a, i), vb = number(b, i);
                if (va != vb) return va < vb;
            }
            return false;
        }

        private static String[] build(String s) { return s.substring(s.indexOf('-') + 1).replaceAll("^\\D+", "").split("\\D+"); }

        /** 0 where there's none, or none that means anything. */
        private static long number(String[] all, int i) { return i >= all.length || all[i].isEmpty() || all[i].length() > 9 ? 0 : Long.parseLong(all[i]); }

        /** A film with its own IMDb id may go to its streams: not a series (which episode is next isn't known here), nor an id of another kind. */
        static boolean now(Nuvio.Item it) {
            return "movie".equals(it.type) && !it.numbered && it.imdbId != null && it.imdbId.matches("tt\\d+");
        }

        /** A film whose IMDb id TMDB can tell; never by an id only guessed from the name, which could be a namesake's. */
        static boolean afterLookup(Nuvio.Item it) {
            return "movie".equals(it.type) && !it.numbered && !now(it) && it.tmdbId > 0 && !it.guess();
        }
    }

    /** How long finding that id may keep you waiting; after that the film's page opens, as before 1.9.2. */
    private static final long STREAMS_LOOKUP_MS = 2500, STREAMS_SAY_MS = 600;

    /** Whether {@code it} goes to its list of streams in {@code target}, at once or once its id is known; else to its page, by today's link. */
    private static boolean toStreams(Context c, Nuvio.Item it, String target) {
        return (Streams.now(it) || Streams.afterLookup(it) && !TextUtils.isEmpty(tmdbKey(c))) && takesStreams(c, target);
    }

    /** Whether {@code target}, as it's on this TV, is one that a film can go straight to its streams in. */
    static boolean takesStreams(Context c, String target) {
        String version = null;
        try { version = c.getPackageManager().getPackageInfo(target, 0).versionName; } catch (Throwable ignored) {}
        return Streams.takes(target, version);
    }

    /** The start Nuvio's own Continue watching cards give it, to the screen of it that answers its links. */
    private static boolean startStreams(Context c, String title, String pkg, String imdb) {
        android.content.pm.ResolveInfo r = c.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_VIEW, Uri.parse("nuvio://movie/" + imdb)).setPackage(pkg), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        if (r == null || r.activityInfo == null) return false;
        Intent i = new Intent().setClassName(pkg, r.activityInfo.name).putExtra("contentId", imdb).putExtra("contentType", "movie")
                .putExtra("videoId", imdb).putExtra("name", title).putExtra("launchMode", "stream");
        if (!Apps.start(c, i)) return false;
        Apps.noteLaunch(c, pkg);
        return true;
    }

    /**
     * Opens a title in a Nuvio app by its TMDB id, else its IMDb id, or in VesperTV by both; the app itself when no
     * link works. Never by a TMDB id that's only a guess next to the title's own IMDb id: the two could be two titles.
     * {@code imdb}: the IMDb id just looked up, or null.
     */
    private static boolean launchTitle(Context c, Nuvio.Item it, String target, String imdb) {
        List<String> links = new ArrayList<>();
        if (U.VESPERTV.equals(target)) {
            String link = LocaleCfg.vesperTvUri(it.type, imdb != null ? imdb : it.imdbId, it.linkId());
            if (link != null) links.add(link);
        } else if (it.linkId() > 0) {
            links.add("nuvio://tmdb/" + it.type + "/" + it.tmdbId);
        } else {
            links.add("nuvio://" + it.type + "/" + it.imdbId);
            links.add("nuvio://detail/" + it.type + "/" + it.imdbId);
        }
        for (String l : links) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(l)).setPackage(target);
            if (Apps.start(c, i)) { Apps.noteLaunch(c, target); return true; }
        }
        return openApp(c, target, it.title);
    }

    private static boolean launchStremio(Context c, String pkg, String type, String imdbId, String title) {
        String uri = LocaleCfg.stremioUri(type, imdbId);
        if (uri != null) {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(pkg);
            if (Apps.start(c, i)) { Apps.noteLaunch(c, pkg); return true; }
            // Another Stremio app that takes the link, never any app: a Nuvio app takes stremio:// links too, but
            // only to install add-ons, and would just open.
            try {
                Intent any = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
                for (android.content.pm.ResolveInfo ri : c.getPackageManager().queryIntentActivities(any, 0)) {
                    String p = ri.activityInfo == null ? null : ri.activityInfo.packageName;
                    if (p == null || p.equals(pkg) || !U.isStremioPkg(p)) continue;
                    if (Apps.start(c, new Intent(any).setPackage(p))) { Apps.noteLaunch(c, p); return true; }
                }
            } catch (Throwable ignored) {}
        }
        return openApp(c, pkg, title);
    }

    /** Resolves and caches a title's IMDb ID (tt...) via TMDB external_ids for Stremio deep links. */
    static String resolveImdbId(Context c, Nuvio.Item it) {
        if (it == null) return null;
        if (!TextUtils.isEmpty(it.imdbId) && it.imdbId.startsWith("tt")) return it.imdbId;
        String k = tmdbKey(c);
        if (TextUtils.isEmpty(k) || it.tmdbId <= 0) return null;
        boolean series = "series".equals(it.type);
        JSONObject o = cachedObj(c, "https://api.themoviedb.org/3/" + (series ? "tv" : "movie") + "/" + it.tmdbId
                + "/external_ids?api_key=" + k);
        if (o == null) return null;
        String imdb = o.optString("imdb_id", "");
        if (imdb.startsWith("tt")) {
            if (!it.guess()) it.imdbId = imdb; // a guess's stays out of the title: it would pass for its own
            return imdb;
        }
        return null;
    }

    // ---------------------------------------------------------------- http + disk cache

    private static JSONObject cachedObj(Context c, String url) {
        return cachedObj(c, url, 6 * 3600_000L);
    }

    private static JSONObject cachedObj(Context c, String url, long maxAgeMs) {
        try {
            File f = Img.file(c, "json:" + url);
            String body = null;
            boolean fresh = f.exists() && System.currentTimeMillis() - f.lastModified() < maxAgeMs;
            if (!fresh) {
                body = get(url);
                if (body != null) Img.save(c, f, body.getBytes("UTF-8")); // never half an answer on the TV (1.9.0)
            }
            if (body == null && f.exists()) body = read(f);
            return body == null ? null : new JSONObject(body);
        } catch (Throwable t) {
            Log.w(TAG, "get " + url.replaceAll("api_key=[^&]+", "api_key=…"), t);
            return null;
        }
    }

    /** The TV's saved copy of {@code url}, however old; null when there is none (never the network). */
    private static JSONObject savedObj(Context c, String url) {
        try {
            File f = Img.file(c, "json:" + url);
            return f.isFile() && f.length() > 0 ? new JSONObject(read(f)) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static JSONArray cachedGet(Context c, String url, String arrayKey) {
        return cachedGet(c, url, arrayKey, 6 * 3600_000L);
    }

    private static JSONArray cachedGet(Context c, String url, String arrayKey, long maxAgeMs) {
        JSONObject o = cachedObj(c, url, maxAgeMs);
        return o == null ? null : o.optJSONArray(arrayKey);
    }

    /** Fetches multiple cached TMDB URLs concurrently when any are cold/stale (zero thread overhead when warm). */
    static JSONArray[] cachedGetAll(final Context c, final String[] urls, final String arrayKey, final long maxAgeMs) {
        JSONObject[] all = cachedObjAll(c, urls, maxAgeMs);
        JSONArray[] out = new JSONArray[all.length];
        for (int i = 0; i < all.length; i++) out[i] = all[i] == null ? null : all[i].optJSONArray(arrayKey);
        return out;
    }

    /** The same, each answer whole (1.9.2: with its number of pages). */
    private static JSONObject[] cachedObjAll(final Context c, final String[] urls, final long maxAgeMs) {
        final JSONObject[] out = new JSONObject[urls.length];
        Thread[] workers = new Thread[urls.length];
        long now = System.currentTimeMillis();
        for (int i = 0; i < urls.length; i++) {
            final String u = urls[i];
            if (u == null) continue;
            boolean fresh = false;
            try {
                File f = Img.file(c, "json:" + u);
                fresh = f.exists() && now - f.lastModified() < maxAgeMs;
            } catch (Throwable ignored) {}
            if (fresh) {
                out[i] = cachedObj(c, u, maxAgeMs);
            } else {
                final int idx = i;
                workers[i] = new Thread(() -> out[idx] = cachedObj(c, u, maxAgeMs), "tmdb-" + i);
                workers[i].start();
            }
        }
        // One shared deadline, longer than a single request may take (8 s connect + 15 s read), so a slow answer is
        // still used. Anything not back by then falls back to the last saved copy, as the one-by-one fetch did.
        long end = System.currentTimeMillis() + 25_000L;
        for (Thread w : workers) {
            if (w == null) continue;
            long left = end - System.currentTimeMillis();
            if (left > 0) try { w.join(left); } catch (InterruptedException ignored) {}
        }
        JSONObject[] res = out.clone(); // a late worker must not change what the caller is reading
        for (int i = 0; i < urls.length; i++) {
            if (res[i] == null && urls[i] != null) res[i] = savedObj(c, urls[i]);
        }
        return res;
    }

    private static String get(String url) {
        HttpURLConnection con = null;
        try {
            String[] req = Http.prepareTmdbRequest(url);
            con = (HttpURLConnection) new URL(req[0]).openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(15000);
            con.setRequestProperty("User-Agent", "VesperHome/1.2 (Android TV)");
            if (req[1] != null) con.setRequestProperty("Authorization", "Bearer " + req[1]);
            if (con.getResponseCode() != 200) return null;
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                int n;
                while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                return bo.toString("UTF-8");
            }
        } catch (Throwable t) {
            return null;
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String read(File f) throws Exception {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toString("UTF-8");
        }
    }
}
