# Changelog

All notable changes to **Vesper Home** (`com.vesper.home`).  
Every release is published under the permanent [`latest`](https://github.com/KC900/vesper-home/releases/tag/latest) release tag — **Downloader code: `4975548`**.

---

## v1.3.1 — 2026-12-07
- **My playlist fixes:**
  - **Remove** now also reaches a TV guide or Home tile that is already open: neither keeps showing or playing the removed list, and a guide download still running for it stops. Its favourites go too.
  - A new playlist link replaces the old guide link. **Use the playlist's own guide** (Settings menu and phone page) drops just the guide link.
  - **Reload now** says when the download failed (an expired subscription, say), right in the Settings row, instead of quietly showing the saved copy.
  - A typo in the address, a certificate problem or an HTTP 4xx error is reported straight away instead of being saved and retried every 30 minutes (a connection that drops mid-download is still retried). A bare home-network address (`192.168.x.x:port/…`, `nas:34400/…`) gets `http://`.
  - The guide opens with the saved channels at once and refreshes them in the background, without restarting the channel you're watching. Changing the guide link while a guide download is running no longer leaves you without a guide for half an hour.
  - Plain (not gzipped) guides over 200 MB are no longer cut off; a guide that breaks off is tried again in a few hours instead of a day (once: if it breaks off again, the next try is the next day). Fewer programmes are held in memory, and a guide too big for the TV no longer crashes it.
  - Guide matching: a guide's `One.be` fills both `One.be@HD` and `One.be@SD`; a space-separated `url-tvg` list works; `#EXTVLCOPT` / `#EXTGRP` lines before `#EXTINF` count; channel ids stay unique; a programme without a stop time no longer hides the next one.
  - HLS links from your playlist play the link as given when no quality variant is picked; logo links are no longer written to the log; clearer phone page messages ("Saved ✓ · 155 channels", partial saves in amber, the guide field waits for a playlist).
- **Guide look:** the now line sits behind the titles, cells too narrow for a title stay empty, channels without a guide say "No TV guide" (or "Loading guide…") instead of repeating their name, long names wrap to two lines, dark logos turn white and missing logos show initials. A channel that fails shows a clear message on a dark screen instead of the last channel's frozen picture, and radio says "Audio only". On My playlist the Language and Working filters are hidden, "Undefined" is shown as **Other** at the end, and the count says when the list was updated.
- **Menus:** darker backdrop behind menus and dialogs; **Remove your playlist?** has Cancel focused and Remove in red.
- **Home look:**
  - Every shelf now fits the screen the same way: whole cards from the left margin to the right one, the same gap between all cards, then a small peek of the next card. Posters and service tiles line up with the row headings, and the Watchlist / For you switch takes a full column, so For you and the services line up column for column.
  - Kids' titles in Continue watching carry a small **KIDS** badge on the thumbnail instead of a chip between the cards (which pushed the last card off screen).
  - Easier to read: bigger, lighter text next to row headings ("on Nuvio", "because you liked …", "OK to switch"), darker glass behind the clock and the Search / Settings buttons, bigger spotlight page dots, and a bigger "● LIVE" on the dock's Live TV tile.
  - Dock: the same gap between all tiles, a thin divider before Live TV and All apps, and a 3×3 All apps icon.
  - Right on the last card of a shelf (or Left on the first) keeps focus there with a small nudge, instead of jumping to the Settings button. The dock's ends nudge too.
  - A focused streaming service keeps its logo (lighter tile and focus ring) instead of playing a brand animation that looked soft on 4K TVs and ended on a smaller logo.
  - Streaming service logos are the same visual size: each logo is trimmed to its own outline and given the same area, so Apple TV+, AMC+ and Disney+ no longer look twice as big as Netflix, and Crave is no longer a speck. Crave, Hayu and MagellanTV keep their own background colour on the tile.
  - Every card, tile and button on Home zooms by the same small amount when focused (it used to range from 3% to 7%).
  - Posters, Continue watching thumbnails and service logos fade in when they arrive instead of popping in; pictures that are already loaded show at once.
  - A Continue watching title or episode name that doesn't fit scrolls while its card is focused.
  - **Mono** theme: the accent is a softer grey-white, so progress bars and highlights stand out from the white text and focus ring.

## v1.3.0 — 2026-12-07
- **Bring your own playlist (Live TV):** add your own M3U/M3U8 link, and optionally an XMLTV guide link, under **Phone setup (QR) → Advanced → My playlist**. Its live channels appear in the TV guide as **📺 My playlist** next to the free sources, with your playlist's groups as categories, `tvg-logo` logos, favourites, zapping, the overlay guide and the Home tile's "On now" preview. Films and series in provider lists are left out.
  - Honours `#EXTVLCOPT:http-user-agent` / `http-referrer` and Kodi-style `link|Header=…`; duplicate entries of a channel become **Try another link**. Tags such as `(1080p)`, `[Not 24/7]` and `[Geo-blocked]` are dropped from channel names.
  - Non-HLS playlist links (`.ts`, Xtream `/live/…`) open straight in the player with no extra connection first (safe for one-connection subscriptions and one-time links); the variant check for the free channels now stops after a few bytes on video streams.
  - The guide (`url-tvg` / `x-tvg-url` from the playlist when no guide link is given; `.xml` or `.xml.gz`) is streamed once a day, keeping only your channels for the next ~30 hours. Channels match on `tvg-id`, else on name.
  - Playlist links often contain a login: they stay on the TV, are never logged and are masked after saving (only the channel count is shown). **Settings → Device & Live TV → My playlist** reloads it now or removes it from the TV.
- **Personalized "For you" picks (shared Watchlist shelf):** on-device TMDB recommendations built from your Watchlist ("liked") and Continue watching ("watched") titles — ranked by multi-seed agreement, quality, recency, and a subtle daily shuffle, filtered for quality/release date/kids, cached for 24 h, with long-press **Not interested** and a **Settings → Home & Discovery → For you picks** toggle. Built right into the Watchlist shelf with a leading **For you / Watchlist** switch tile so shelves stay a clean 3 rows.
- **Easier-to-read shelves:** Continue watching cards are now dark glass with shadowed text, the Kids divider is a small chip, and the background darkens behind the shelves. While the shelves are open the hero drops its top label (Live TV keeps "On now"), and the **For you** heading shows why the focused pick is there ("because you liked …").
- **Continue watching opens in the app it came from:** fixed a bug where opening Details on a Jellyfin / Wholphin / Moonfin / YouTube / Nuvio Arc Continue watching card caused resuming it afterward to jump to Nuvio/Stremio instead of its publishing app. Vesper now always uses the source app's own resume link first and never hijacks other apps' cards.
- **Smart Watch Next button labels:** reads Android TV's `watch_next_type` so Details and long-press menus show **Continue watching**, **Play next episode**, **Watch new episode**, or **Open in \<App\>** accurately.
- **Continue watching access (setup checklist):** step 4 is now **Continue watching access** and marks complete as soon as the TV listings permission is granted (counts Nuvio + Jellyfin + other TV apps, so non-Nuvio users are no longer stuck at 3/4).
- **Back on Vesper after an update:** updating Vesper while its Home is on screen (adb, `update-vesper.bat`, rollback) no longer leaves the TV on the stock Android TV home screen. Takes effect from the update after this one.

## v1.2.1 — 2026-12-07
- **Fix sideload / Downloader launch entry:** opening Vesper Home from Downloader or the Android TV apps row now launches straight into the **Vesper Home** launcher (`HomeActivity`) instead of only opening the Settings drawer.

## v1.2.0 — 2026-12-06
- **Content region** (**Settings → Home & Discovery → Content region**): pick `Auto` (from TV locale) or a country preset so streaming service catalogs and releases match your region. Services unavailable locally (e.g. Hulu, Peacock, Starz, Tubi) automatically fall back to their home catalog with a subtle badge on the service page.
- **Content language** (**Settings → Home & Discovery → Content language**): localizes TMDB titles, descriptions, logos, trailers, and search across English, French, Spanish (ES/LATAM), Portuguese (BR/PT), Dutch, German, and Italian, with automatic English fallbacks when a translation is missing.
- **Stremio + "Open with…"** (**Settings → Apps & sources → Player app**): choose your default playback app (Auto, any installed Nuvio fork, or **Stremio** with direct IMDb deep links). On any title's Details page, tap **Open** to launch your default player, or **long-press Open** for a Liquid Glass list of your installed Watch apps.
- **Hide from Continue watching**: long-press any Continue watching card to hide it. Hidden titles automatically reappear if you watch them again later, or can be restored anytime under **Settings → Apps & sources → Show hidden Continue watching**.

## v1.1.3 — 2026-12-06
- **Phone setup (QR) UX overhaul:**
  - Added a collapsible **"How do I get a free key? (2 min)"** 4-step TMDB guide right on the phone page.
  - Tucked optional **Live TV add-on URL** (now auto-prepends `https://`) and **NextDNS Profile ID** under a collapsible **Advanced** section and removed the unused NextDNS API key field.
  - Turned off mobile autocorrect/auto-capitalization on setup inputs, stripped accidental spaces from pasted keys, and enabled partial saves (valid fields save even if another field fails).
  - Moved custom icon upload/reset feedback inline into each app's row.
  - Unified naming to **Phone setup (QR)** across Settings and the Setup checklist.
- **Weather race fix:** an in-flight automatic IP lookup no longer overwrites a manual city saved mid-lookup, and Home reloads weather immediately when location changes.
- **Spotlight labels:** titles from TMDB's daily trending list are now labelled **Trending today**.

## v1.1.2 — 2026-12-06
- **TMDB v4 Read Access Tokens fixed everywhere:** `eyJ…` tokens now authenticate properly across spotlight, logos, details, search, and person pages (not just during key verification).
- **Phone setup reliability:** dedicated bounded thread pool (never blocked by background fetches), 5 s header timeout to drop idle browser preconnects, 20 s body timeout for 5 MB icon uploads, lazy-loaded app icons, live **"✓ Phone connected"** status on the TV, and 45 s Wi-Fi/VPN/iPhone troubleshooting tips.
- **Weather fallbacks + manual city picker:** falls back across `ipapi.co` → `geojs.io` → `ipwho.is` with 5 s timeouts, 7-day auto-location cache, and retry backoff; added **Settings → More appearance options → Weather location** and a **Weather city** field on the Phone setup page.
- **Configurable spotlight refresh ("New titles every"):** choose `1 hour`, `3 hours`, `6 hours`, `12 hours`, or `Daily` under **Settings → Home & Discovery**, backed by a larger TMDB pool (`trending/week` pages 1–2 + `trending/day`) shuffled deterministically per batch.

## v1.1.1 — 2026-12-05
- **Custom icons for built-in Vesper tiles:** upload custom icons for **Live TV**, **All apps**, and **Settings** from the Phone setup page.
- **Safe uninstall & default home:** stopped disabling Google's launcher, added **Uninstall Vesper** in Settings, and added Android's built-in **Default home app** chooser (`RoleManager`) plus guided Accessibility setup (no PC needed).
- **4-step Setup checklist:** one screen covering TMDB key, Default home app, Home button (Accessibility), and Nuvio connection.
- **Update checker & VPN-safe QR:** daily/manual GitHub `latest` check in **Settings → About**, and VPN interface filtering so the QR code uses your real LAN IP.

## v1.1.0 — 2026-12-05
- **Phone setup (QR) & custom app icons:** built-in local-Wi-Fi web server gated by a per-session random token for pasting keys and uploading PNG/JPG/WebP app icons from your phone.
- **Temperature unit toggle:** choose `°C` or `°F` for weather.
- **Automatic Nuvio fork detection:** discovers Nuvio, Nuvio Arc, Nuvio KE, Nuvio Enhanced, and other `nuvio://` forks automatically.
- **Downloader code `4975548`:** permanent shortcut pointing to the latest release APK.

## v1.0.0 — 2026-12-03
- Initial **Vesper Home** release (forked and rebuilt from Horizon Home Kit): full-screen TMDB spotlight with official logos, Cinema Dock, sliding Continue watching / Watchlist / 21 streaming service shelves, Details & Cast/Director filmography pages, voice & keyboard search, 8 liquid-glass themes, weather-reactive Atmosphere, Shield Home-button handler & Netflix-button kill switch, Storage cache cleaner, and Mac/Windows ADB toolkits.
