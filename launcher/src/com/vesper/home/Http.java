package com.vesper.home;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class Http {
    private Http() {}

    /**
     * If a TMDB URL carries a v4 Read Access Token (JWT starting with "eyJ") in api_key=,
     * moves it into an Authorization: Bearer header so both TMDB key formats work seamlessly.
     * Returns {effectiveUrl, bearerTokenOrNull}.
     */
    static String[] prepareTmdbRequest(String url) {
        if (url == null || !url.startsWith("https://api.themoviedb.org/")) return new String[] {url, null};
        int idx = url.indexOf("api_key=");
        if (idx < 0) return new String[] {url, null};
        int valStart = idx + 8;
        int amp = url.indexOf('&', valStart);
        String key = amp < 0 ? url.substring(valStart) : url.substring(valStart, amp);
        if (!key.startsWith("eyJ")) return new String[] {url, null};
        String before = url.substring(0, idx);
        String after = amp < 0 ? "" : url.substring(amp + 1);
        String cleaned;
        if (after.isEmpty()) {
            cleaned = before.endsWith("?") || before.endsWith("&") ? before.substring(0, before.length() - 1) : before;
        } else {
            cleaned = before + after;
        }
        return new String[] {cleaned, key};
    }

    static String get(String url) throws Exception {
        return get(url, 8000, 12000);
    }

    static String get(String url, int connectMs, int readMs) throws Exception {
        String[] req = prepareTmdbRequest(url);
        HttpURLConnection con = (HttpURLConnection) new URL(req[0]).openConnection();
        try {
            con.setConnectTimeout(connectMs);
            con.setReadTimeout(readMs);
            con.setRequestProperty("User-Agent", "VesperHome/2.0 (Android TV)");
            if (req[1] != null) con.setRequestProperty("Authorization", "Bearer " + req[1]);
            if (con.getResponseCode() != 200) throw new Exception("HTTP " + con.getResponseCode());
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0) bo.write(b, 0, n);
                return bo.toString("UTF-8");
            }
        } finally {
            con.disconnect();
        }
    }
}
