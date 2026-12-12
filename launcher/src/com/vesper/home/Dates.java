package com.vesper.home;

import java.time.LocalDate;
import java.util.List;

/**
 * The one short date note on Details' metadata line ("At home since 14 Oct", "In cinemas", "New episode Sat 12 Dec ·
 * S2 E5", "Ended"), worked out from what TMDB's details call already returns: no extra requests. Plain Java, for the
 * host checks; English day and month names, as the rest of Vesper.
 */
final class Dates {
    private Dates() {}

    /** TMDB's release types: 2 limited, 3 in cinemas, 4 digital (to stream, rent or buy). */
    static final String LIMITED = "2", CINEMA = "3", DIGITAL = "4";
    /** "At home since …" while it's news; after that the year on the line says enough. */
    static final int AT_HOME_DAYS = 120;
    /** A cinema release this recent, with no home release yet, reads "In cinemas". */
    static final int CINEMA_DAYS = 120;
    /** How far ahead an announced date is shown ("At home from 3 Jan", "In cinemas from …", "Starts …"). */
    static final int AHEAD_DAYS = 180;

    private static final String[] DAYS = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
    private static final String[] MONTHS = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};

    /** "2025-10-14" or "2025-10-14T00:00:00.000Z" to a date; null for anything else. */
    static LocalDate parse(String s) {
        if (s == null || s.length() < 10 || s.charAt(4) != '-' || s.charAt(7) != '-') return null;
        try {
            return LocalDate.of(Integer.parseInt(s.substring(0, 4)), Integer.parseInt(s.substring(5, 7)),
                    Integer.parseInt(s.substring(8, 10)));
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** "14 Oct", with the year when it isn't this year's ("14 Oct 2025"). */
    static String day(LocalDate d, LocalDate today) {
        String s = d.getDayOfMonth() + " " + MONTHS[d.getMonthValue() - 1];
        return d.getYear() == today.getYear() ? s : s + " " + d.getYear();
    }

    /** "today", "tomorrow", or "Sat 12 Dec" (with the year when it isn't this year's). */
    static String weekday(LocalDate d, LocalDate today) {
        if (d.equals(today)) return "today";
        if (d.equals(today.plusDays(1))) return "tomorrow";
        return DAYS[d.getDayOfWeek().getValue() - 1] + " " + day(d, today);
    }

    /**
     * A film's note in the content region. {@code rows}: {country, release type, date} as TMDB's release_dates gives
     * them. Only the region's own dates count: another country's cinema or streaming date would be wrong here. Null
     * when there's nothing worth saying (an older film, or no dates for the region).
     */
    static String film(List<String[]> rows, String region, LocalDate today) {
        if (rows == null || region == null || region.isEmpty() || today == null) return null;
        LocalDate home = null, cinema = null, cinemaNext = null;
        for (String[] r : rows) {
            if (r == null || r.length < 3 || !region.equalsIgnoreCase(r[0])) continue;
            LocalDate d = parse(r[2]);
            if (d == null) continue;
            if (DIGITAL.equals(r[1])) {
                if (home == null || d.isBefore(home)) home = d;
            } else if (CINEMA.equals(r[1]) || LIMITED.equals(r[1])) {
                if (!d.isAfter(today)) {
                    if (cinema == null || d.isBefore(cinema)) cinema = d;
                } else if (cinemaNext == null || d.isBefore(cinemaNext)) {
                    cinemaNext = d;
                }
            }
        }
        if (home != null && !home.isAfter(today)) {
            return home.isBefore(today.minusDays(AT_HOME_DAYS)) ? null : "At home since " + day(home, today);
        }
        if (cinema != null && !cinema.isBefore(today.minusDays(CINEMA_DAYS))) return "In cinemas";
        if (home != null && !home.isAfter(today.plusDays(AHEAD_DAYS))) return "At home from " + day(home, today);
        if (cinema == null && cinemaNext != null && !cinemaNext.isAfter(today.plusDays(AHEAD_DAYS))) {
            return "In cinemas from " + day(cinemaNext, today);
        }
        return null;
    }

    /**
     * A series' note. {@code status} is TMDB's ("Returning Series", "Ended", "Canceled", "In Production", …); next and
     * last are the next_episode_to_air and last_episode_to_air dates with their season and episode numbers (0 when
     * not known). Null when there's nothing worth saying.
     */
    static String series(String status, String firstAir, String nextAir, int nextSeason, int nextEpisode,
                         String lastAir, int lastSeason, int lastEpisode, LocalDate today) {
        if (today == null) return null;
        LocalDate next = parse(nextAir), last = parse(lastAir), first = parse(firstAir);
        // TMDB moves an episode to "last" once it has aired, sometimes on its own air date.
        if (last != null && last.equals(today) && (next == null || next.isAfter(today))) {
            return "New episode today" + episode(lastSeason, lastEpisode);
        }
        if (next != null && !next.isBefore(today) && !next.isAfter(today.plusDays(AHEAD_DAYS))) {
            if (first != null && first.equals(next) && first.isAfter(today)) return "Starts " + weekday(first, today);
            return "New episode " + weekday(next, today) + episode(nextSeason, nextEpisode);
        }
        if ("Ended".equalsIgnoreCase(status) || "Canceled".equalsIgnoreCase(status)) return "Ended";
        if (first != null && first.isAfter(today) && !first.isAfter(today.plusDays(AHEAD_DAYS))) {
            return "Starts " + weekday(first, today);
        }
        return null;
    }

    private static String episode(int season, int episode) {
        return season > 0 && episode > 0 ? " · S" + season + " E" + episode : "";
    }
}
