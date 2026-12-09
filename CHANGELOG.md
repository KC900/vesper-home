# Changelog

What changed in each release of **Vesper Home** (`com.vesper.home`).

> [!TIP]
> Every release replaces the APK in the permanent [`latest`](https://github.com/KC900/vesper-home/releases/tag/latest) release, so Downloader code **`4975548`** always installs the newest version. Your settings stay.

| Version | Date | In short |
|---|---|---|
| [v1.4.0](#v140) | 9 Dec 2026 | Household profiles, 24 avatars & phone photos, For you in the spotlight, Backup & Restore, two-panel Settings, a new look |
| [v1.3.3](#v133) | 8 Dec 2026 | 1-click in-app updates, regional spotlight & catalogs, stability fixes |
| [v1.3.2](#v132) | 7 Dec 2026 | Fix tapping Open sending Nuvio to its home screen instead of the title page |
| [v1.3.1](#v131) | 7 Dec 2026 | A tidier Home, an easier-to-read TV guide, a more reliable My playlist |
| [v1.3.0](#v130) | 7 Dec 2026 | Bring your own playlist, For you picks |
| [v1.2.1](#v121) | 7 Dec 2026 | The app icon opens Home |
| [v1.2.0](#v120) | 6 Dec 2026 | Content language and region, Stremio and Open with…, hide from Continue watching |
| [v1.1.3](#v113) | 6 Dec 2026 | Phone setup polish, weather fix |
| [v1.1.2](#v112) | 6 Dec 2026 | TMDB tokens everywhere, steadier phone setup, weather city, spotlight timer |
| [v1.1.1](#v111) | 5 Dec 2026 | Custom icons for Vesper's tiles, safe uninstall, setup checklist, update check |
| [v1.1.0](#v110) | 5 Dec 2026 | Phone setup (QR), °C / °F, Nuvio forks |
| [v1.0.0](#v100) | 3 Dec 2026 | First release |

---

## v1.4.0

*9 December 2026*

**In short:** Household profiles (with 24 built-in avatars + phone photos), per-profile Continue watching, personalized picks woven into the Spotlight, Settings Backup & Restore, a redesigned floating two-panel Settings screen, and a new Vesper icon and look.

### Profiles & Avatars
- **Quick switch on Home:** once you add a 2nd profile under **Settings → Profiles**, a circular avatar chip appears next to Search to open *"Who's watching?"* (solo TVs stay completely clutter-free).
- **Optional wake picker:** turn on **Ask who's watching on wake** in **Settings → Profiles** to show the picker when the TV starts or wakes from standby, also when you switch the TV off and on with its own remote. It waits for your pick, so it's still there when a slow TV finally shows a picture; Back or OK keeps the current profile.
- **Personal per profile:** Watchlist, For you, Continue watching ownership, Live TV favourites, Theme, Atmosphere, Content language, and Spotlight preferences (including how often it changes title and picks new ones) switch cleanly per person. TMDB key, Content region, Weather, Player app, My playlist, and apps stay shared.
- **24 built-in avatars + Phone photos:** choose colour & initial, 24 crisp Canvas-drawn avatars in a 6×4 picker, or upload a circular photo from your phone via **Phone setup (QR)** (stored locally on your TV).
- **Per-profile Continue watching:** new titles belong to whoever was watching, a title two people open shows on both rows, and holding OK offers **Not mine**, **It's \<name\>'s**, and **Show for everyone**. What you watched before adding profiles stays on everyone's row until you sort it, even when someone else opens it once.
- **Turn profiles off again:** delete profiles down to one, then choose **Turn off profiles** on it under **Settings → Profiles**. Vesper goes back to one shared Home; that profile's Watchlist, theme, language, For you picks and Live TV favourites stay on the TV. A TV without profiles shows a short explanation and **+ Add profile** instead of a stand-in profile.

### Spotlight & Backup
- **Mix For you in spotlight:** personalized picks from what you watch and save now weave into the main Home spotlight (toggleable per profile under **Settings → Spotlight & For you**).
- **Settings Backup & Restore:** export or restore all settings (including a weather city you picked yourself), profiles, watchlists, Live TV favourites, and avatar photos as a single JSON file through **Settings → Backup & updates → Phone setup & backup (QR)** (TMDB key, NextDNS key and private playlist links left out unless you tick them in). A damaged or incomplete backup file is refused before anything on the TV changes.

### Two-Panel Settings
- **Floating Liquid Glass two-panel layout:** left category rail updates the right detail pane live as you arrow up and down — no more drilling in and out of nested sub-pages. Press **Right** (or OK) to edit a section, and **Left** (or Back) to hop back to categories.
- **Personal vs TV-wide clarity:** with 2+ profiles, your active profile switcher sits at the top of the rail, **For \<name\>** holds what follows the profile (**Look & theme**, **Spotlight & For you**), and **This TV** holds what everyone shares (**Profiles**, **Layout & weather**, **Apps & sources**, **Live TV**, **Device & storage**, **Backup & updates**), reinforced by **Personal / Shared** badges in the detail header. On a solo TV the first group stays a clean **Look & home**.
- **Visual TV controls & Live Theme Peek:** **Look & theme** features a 4×2 colour swatch grid for all 8 themes and a 4×2 Atmosphere pill grid, and softens the glass so you can see the Home backdrop react live. **Device & storage** opens with a visual internal-storage bar and 1-click cache cleaner, and **Sleep timer** stays pinned at the bottom of the rail.
- **Auto content region follows where the TV is:** *Auto* now uses the country of your weather location before the TV's language setting, so a Belgian TV set to English (United States) gets Belgian releases instead of American ones.
- **Messages in the help bar:** confirmations like *You're on the latest version* show in the bar under the settings instead of on top of them.
- **Opens where you left off setting up:** a new TV opens Settings on the **Setup checklist**; once only one step is left, Settings opens on **Look & theme** and the checklist waits in the rail with its 3/4.

### The Vesper look
- **New app icon and TV banner:** an evening star and the *vesper* wordmark replace the last Horizon artwork in the TV's app list and launcher row.
- **Avatars redrawn:** warm-white drawings with small dark details on your own profile colour, balanced so a bear and a cactus look the same size. The chooser starts with a varied row (fox, owl, robot, planet, clapper, headphones); every avatar is still there and a saved choice stays the same.
- **Clearer *Who's watching?*:** every card lines up at the same height, focus is a white ring, and the active profile has a small check badge in your theme's colour as well as *Active*.
- **Clearer Settings icons:** **Device & storage** shows a drive and **Backup & updates** an archive box.

---

## v1.3.3

*8 December 2026*

**In short:** 1-click in-app updates right from Settings (no Downloader needed), Content region that actually shapes your spotlight and streaming catalogs, plus stability & navigation fixes.

### Updates
- **1-click in-app updates:** when a newer Vesper version is out, a subtle dot appears on the top-right Settings icon and **Settings → Device & Live TV → About** lets you download, SHA-256 verify, and install the APK directly via Android's package installer (Downloader code `4975548` still works too). Android asks you to confirm the install, and Settings says so.
- **Only real Vesper updates are installed:** before handing an update to Android, Vesper checks that the download is Vesper Home, signed with the same key as the installed app, and a higher version. Anything else is refused with a clear message instead of Android's "App not installed". If the release title and the APK ever disagree, you get "This TV already has this version or newer" instead of reinstalling the same version.
- **Back to Home after a 1-click update:** an update started from **Settings → About → Install now** lands on Vesper's Home (with the Home button turned on), not Google's home screen. This applies to updates installed from 1.3.3 onwards.
- **Check for updates toggle:** turn automatic once-a-day update checks on or off anytime under **Settings → Device & Live TV → Check for updates**.

### Content region
- **The spotlight follows your region:** outside the US, *New* films are the ones released in your country (in cinemas or online), *New* and *Popular* series and *Popular* films are ones you can stream there, and released titles made in your country take turns with trending, labelled *From India*, *From Belgium*, and so on. Trending itself stays worldwide (TMDB has no per-country trending). With the region set to the United States, nothing changes.
- **Service pages open with local titles:** outside the US, a service page starts with *Series from \<country\>* and *Movies from \<country\>* when the service has at least 4 qualifying full-length titles (filtering out short films and low-vote filler).
- **Disney+ in India:** the Disney+ page shows what streams on JioHotstar (TMDB provider `2336`), which is how Disney+ is sold in India, instead of falling back to the US catalog.
- **Says when a TMDB key is missing:** Content region and Content language only change what TMDB sends, so without a TMDB key they now say *Needs TMDB key* and offer to add one, and service pages say *TMDB key needed for \<country\>*.

### Stability & bug fixes
- **Settings never stalls during catalog loads:** streaming service network requests now run unlocked in `Streaming.loadSync`, so switching Content language/region in Settings or opening a service page never waits on background downloads (with a cache-generation guard so stale loads can't overwrite a fresh switch).
- **Service page navigation:** pressing **Down** on the last row no longer scrolls it up under the header, and pressing **Right** at the end of a row stays on the last poster instead of jumping into the next row.
- **Settings Home screen status:** **Settings → Device & Live TV → Home screen** now displays *Vesper (Home button)* when Vesper's Home-button accessibility service is active while Google TV remains Android's fallback launcher.
- **Live TV playback & listings:** leaving Live TV mid-tune now cancels pending `bestVariant()` playback so audio can't start behind Home, and returning to Live TV after 15+ minutes automatically refreshes expired listings (including full channel schedules).
- **Image cache cleanup:** `Img.trim()` now skips active downloads and only removes stale `.part` files older than 5 minutes, preventing missing artwork on startup.
- **Phone setup:** apostrophes in weather city names (e.g. *O'Fallon*) are now HTML-escaped cleanly, and pasting a full Live TV add-on link ending in `/manifest.json` now normalizes identically across Phone setup and ADB config.
- **Live TV worker & scripts:** exported M3U playlists in `livetv-addon` now respect the selected stream source filter, web config presets rebuild language and category-row chips in place, `mac/health-check.command` recognizes all supported Nuvio forks and Stremio, and `windows/update-vesper.bat` stops with an error if `adb install` fails.

## v1.3.2

*7 December 2026*

- **Open goes straight to the title page in Nuvio again:** Nuvio registers the `stremio://` scheme for installing Stremio add-ons, which caused Vesper's player detection (added in v1.2.0) to misclassify Nuvio and Nuvio Arc as Stremio and send `stremio:///detail/…` links instead of `nuvio://tmdb/…` links. Nuvio builds are now excluded from Stremio detection, and saved custom Nuvio forks are discovered reliably after a cold start.

## v1.3.1

*7 December 2026*

**In short:** Home lines up and reads better, the TV guide is easier to read, and My playlist copes with removed links, failed downloads and big guides.

### Home

- **One grid for every shelf:** whole cards from the left margin to the right one, the same gap between all cards, then a small peek of the next card. Posters and service tiles line up with the row headings, and For you lines up with the services column for column.
- **Even service logos:** each logo is trimmed to its own outline and given the same area. Apple TV+, AMC+ and Disney+ no longer look twice as big as Netflix, and Crave is no longer a speck. Crave, Hayu and MagellanTV keep their own background colour.
- **No brand animation on focus:** a focused service keeps its logo, with a lighter tile and the focus ring. The animation looked soft on 4K TVs and ended on a smaller logo.
- **KIDS badge:** kids' titles in Continue watching get a small badge on the thumbnail. It replaces the chip between the cards, which pushed the last card off screen.
- **Long titles scroll:** a Continue watching title or episode name that doesn't fit scrolls while its card is focused.
- **Smooth pictures:** posters, thumbnails and service logos fade in when they arrive. Pictures that are already loaded show at once.
- **One focus zoom:** every card, tile and button grows by the same small amount (it used to range from 3% to 7%).
- **Focus stays in the row:** Right on the last card (or Left on the first) gives a small nudge instead of jumping to the Settings button. The dock's ends nudge too.
- **Dock:** the same gap between all tiles, a thin divider before Live TV and All apps, and a 3×3 All apps icon.
- **Easier to read:** bigger, lighter text next to row headings ("on Nuvio", "because you liked …", "OK to switch"), darker glass behind the clock and the Search and Settings buttons, bigger spotlight page dots, and a bigger "● LIVE" on the Live TV tile.
- **Mono theme:** the accent is a softer grey-white, so progress bars and highlights stand out from the white text.

### TV guide and menus

- The now line sits behind the titles, and cells too narrow for a title stay empty.
- Channels without a guide say "No TV guide" (or "Loading guide…") instead of repeating their name. Long names wrap to two lines, dark logos turn white, and missing logos show initials.
- A channel that fails shows a clear message on a dark screen instead of the last channel's frozen picture. Radio says "Audio only".
- On My playlist, the Language and Working filters are hidden, "Undefined" is shown as **Other** at the end, and the count says when the list was updated.
- Menus and dialogs have a darker backdrop. **Remove your playlist?** has Cancel focused and Remove in red.

### My playlist

- **Remove reaches everything:** a TV guide or Home tile that is already open stops showing and playing the removed list, a guide download still running for it stops, and its favourites go too.
- **Guide links:** a new playlist link replaces the old guide link. **Use the playlist's own guide** (in Settings and on the phone page) drops just the guide link.
- **Errors you can see:** **Reload now** says when the download failed (an expired subscription, say), right in the Settings row, instead of quietly showing the saved copy.
- **Bad links are caught at once:** a typo, a certificate problem or an HTTP 4xx error is reported straight away instead of being saved and retried every 30 minutes. A connection that drops mid-download is still retried. A bare home-network address (`192.168.x.x:port/…`, `nas:34400/…`) gets `http://`.
- **Faster guide:** it opens with the saved channels at once and refreshes them in the background, without restarting the channel you're watching. Changing the guide link during a guide download no longer leaves you without a guide for half an hour.
- **Big guides:** plain (not gzipped) guides over 200 MB are no longer cut off. A guide that breaks off is tried again in a few hours instead of a day (once; after that, the next day). Fewer programmes are held in memory, and a guide too big for the TV no longer crashes it.
- **Better matching:** a guide's `One.be` fills both `One.be@HD` and `One.be@SD`, a space-separated `url-tvg` list works, `#EXTVLCOPT` / `#EXTGRP` lines before `#EXTINF` count, channel ids stay unique, and a programme without a stop time no longer hides the next one.
- **Also:** HLS links play as given when no quality variant is picked, logo links are no longer written to the log, and the phone page is clearer ("Saved ✓ · 155 channels", partial saves in amber, the guide field waits for a playlist).

## v1.3.0

*7 December 2026*

**In short:** add your own IPTV playlist to the TV guide, and get personal "For you" picks next to your Watchlist.

### Bring your own playlist (Live TV)

Add your own M3U / M3U8 link, and optionally an XMLTV guide link, under **Phone setup (QR) → Advanced → My playlist**. Its live channels appear in the TV guide as **📺 My playlist** next to the free sources: your groups become categories, with `tvg-logo` logos, favourites, zapping, the overlay guide and the Home tile's "On now" preview. Films and series in provider lists are left out.

- **Streams:** `#EXTVLCOPT:http-user-agent` / `http-referrer` and Kodi-style `link|Header=…` are honoured. Duplicate entries of a channel become **Try another link**, and tags such as `(1080p)`, `[Not 24/7]` and `[Geo-blocked]` are dropped from channel names.
- **One connection at a time:** non-HLS links (`.ts`, Xtream `/live/…`) open straight in the player with no extra connection first, which is safe for one-connection subscriptions and one-time links. The variant check for the free channels now stops after a few bytes on video streams.
- **Guide:** the playlist's own `url-tvg` / `x-tvg-url` is used when you give no guide link (`.xml` or `.xml.gz`). It is streamed once a day, keeping only your channels for the next ~30 hours. Channels match on `tvg-id`, else on their name.
- **Privacy:** playlist links often contain a login. They stay on the TV, are never logged, and are masked after saving (only the channel count is shown). **Settings → Device & Live TV → My playlist** reloads the list or removes it from the TV.

### Home

- **For you picks:** on-device TMDB recommendations built from your Watchlist (what you liked) and Continue watching (what you watched).
  - Ranked by how many of your titles agree, quality and recency, with a small daily shuffle; filtered for quality, release date and kids; cached for 24 hours.
  - Long-press a pick for **Not interested**. Turn them off in **Settings → Home & Discovery → For you picks**.
  - They share the Watchlist shelf behind a **For you / Watchlist** switch tile, so Home stays three rows.
- **Easier-to-read shelves:** Continue watching cards are dark glass with shadowed text, the Kids divider is a small chip, and the background darkens behind the shelves. While the shelves are open the spotlight drops its top label (Live TV keeps "On now"), and the **For you** heading says why a pick is there ("because you liked …").

### Continue watching

- **Opens in the app it came from:** opening Details on a Jellyfin, Wholphin, Moonfin, YouTube or Nuvio Arc card no longer makes the card resume in Nuvio or Stremio. Vesper always uses the source app's own resume link first and never takes over other apps' cards.
- **Accurate button labels:** Details and long-press menus read Android TV's `watch_next_type` and say **Continue watching**, **Play next episode**, **Watch new episode** or **Open in \<App\>**.
- **Setup checklist:** step 4 is now **Continue watching access** and is done as soon as the TV listings permission is granted. It counts Nuvio, Jellyfin and other TV apps, so non-Nuvio users are no longer stuck at 3/4.

### Updates

- **Back on Vesper after an update:** updating Vesper while its Home is on screen (adb, `update-vesper.bat`, rollback) no longer leaves the TV on the stock home screen. This takes effect from the update after this one.

## v1.2.1

*7 December 2026*

- **The app icon opens Home:** opening Vesper Home from Downloader or the Android TV apps row now opens the launcher itself, not just the Settings drawer.

## v1.2.0

*6 December 2026*

**In short:** catalogs in your language and region, a choice of player app, and a way to hide titles from Continue watching.

- **Content region** (**Settings → Home & Discovery → Content region**): `Auto` (from the TV's locale) or a country, so streaming catalogs and release dates match where you live. Services not available locally (Hulu, Peacock, Starz, Tubi, for example) fall back to their home catalog, with a small badge on the service page.
- **Content language** (**Settings → Home & Discovery → Content language**): TMDB titles, descriptions, logos, trailers and search in English, French, Spanish (Spain or Latin America), Portuguese (Brazil or Portugal), Dutch, German or Italian, falling back to English when a translation is missing.
- **Stremio and Open with…** (**Settings → Apps & sources → Player app**): pick the app that plays titles (Auto, any installed Nuvio fork, or **Stremio** with direct IMDb links). On a title's Details page, **Open** uses that app; **long-press Open** lists all your installed watch apps.
- **Hide from Continue watching:** long-press a Continue watching card to hide it. It comes back if you watch it again, or restore it any time in **Settings → Apps & sources → Show hidden Continue watching**.

## v1.1.3

*6 December 2026*

- **Phone setup (QR):**
  - A collapsible **How do I get a free key? (2 min)** guide on the phone page, in 4 steps.
  - The optional **Live TV add-on URL** (now adds `https://` itself) and **NextDNS Profile ID** are tucked under **Advanced**; the unused NextDNS API key field is gone.
  - No autocorrect or auto-capitals in the fields, accidental spaces are stripped from pasted keys, and fields that are valid save even if another one fails.
  - Icon upload and reset messages appear in each app's row.
  - The same name, **Phone setup (QR)**, in Settings and the setup checklist.
- **Weather:** an automatic location lookup still running no longer overwrites a city you just set, and Home reloads the weather as soon as the location changes.
- **Spotlight:** titles from TMDB's daily trending list are labelled **Trending today**.

## v1.1.2

*6 December 2026*

- **TMDB Read Access Tokens work everywhere:** `eyJ…` tokens now work for the spotlight, logos, details, search and person pages, not only when checking the key.
- **Steadier phone setup:**
  - Its own thread pool, so background downloads can't block it.
  - Idle browser preconnects are dropped after 5 seconds, and icon uploads up to 5 MB get 20 seconds.
  - App icons load as you scroll.
  - A live **✓ Phone connected** on the TV, and Wi-Fi, VPN and iPhone tips after 45 seconds.
- **Weather location:** falls back from `ipapi.co` to `geojs.io` to `ipwho.is` (5-second timeouts), keeps a found location for 7 days and retries more slowly after failures. Pick a city yourself in **Settings → More appearance options → Weather location** or on the phone page.
- **New titles every** (**Settings → Home & Discovery**): new spotlight titles every hour, 3, 6 or 12 hours, or daily, from a larger TMDB pool (weekly trending pages 1–2 plus daily trending), shuffled the same way for each batch.

## v1.1.1

*5 December 2026*

- **Custom icons for Vesper's own tiles:** upload icons for **Live TV**, **All apps** and **Settings** from the phone page.
- **Safe uninstall and default home:** Vesper no longer disables Google's launcher. New: **Uninstall Vesper** in Settings, Android's own **Default home app** chooser, and guided Accessibility setup, all without a PC.
- **Setup checklist:** one screen for the TMDB key, Default home app, Home button (Accessibility) and Nuvio connection.
- **Update check and VPN-safe QR:** a daily (or manual) check for a newer release in **Settings → About**, and the QR code skips VPN interfaces so it shows your real home-network address.

## v1.1.0

*5 December 2026*

- **Phone setup (QR) and custom app icons:** a small web server on your Wi-Fi, protected by a random token for each session, for pasting keys and uploading PNG, JPG or WebP app icons from your phone.
- **°C or °F** for the weather.
- **Nuvio forks found automatically:** Nuvio, Nuvio Arc, Nuvio KE, Nuvio Enhanced and other `nuvio://` apps.
- **Downloader code `4975548`:** a permanent shortcut to the latest release APK.

## v1.0.0

*3 December 2026*

The first **Vesper Home** release, forked and rebuilt from Horizon Home Kit:
- a full-screen TMDB spotlight with official logos, and the Cinema Dock
- sliding Continue watching, Watchlist and streaming service shelves (21 services)
- Details pages, and cast and director filmographies
- voice and keyboard search
- 8 liquid-glass themes and the weather-following Atmosphere
- the Shield Home-button handler and Netflix-button kill switch
- the Storage cache cleaner, and the Mac and Windows ADB toolkits
