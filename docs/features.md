# Vesper Home · Features & Live TV

Full overview of what's in Vesper Home 1.9.1. Back to the [README](../README.md), or see [Help & privacy](help-and-privacy.md) and [Build & tools](build-and-tools.md).

## Home

- **Spotlight:** Full-screen trending, new and popular movies and shows with official title logos and "Because you watched…" picks. Set a content region (*Auto* uses your TV's country) for local releases and country-specific picks. **New at home** highlights digital releases from the last 45 days in your region. Any speed you pick under **Settings → Spotlight & feeds → Change title every** holds day and night; on the default speed, Evening mode slows rotation from 12 s to 20 s after sunset. The Spotlight keeps rotating while you rest on **More info**, a Cinema Dock app, **All apps** or the top bar's buttons, and stays put on **Live TV**.
  - **Second country:** Under **Settings → Spotlight & feeds → Second country**, movies and series made in a second country take turns with your region's in the Spotlight (labelled "From \<country\>"), and service pages add **Series from** and **Movies from** rows for it. Release dates and services still follow your main region. Needs a TMDB key.
  - **Titles from:** Under **Settings → Spotlight & feeds → Titles from**, each profile can feed Spotlight (and Ambient) from **Vesper's picks**, **Continue watching** (with episode progress), **Watchlist**, or a movie/series add-on list. Custom lists show in their own order without filters or For you mixed in, and fall back to Vesper's picks if empty.
- **Cinema Dock:** Holds up to 10 of your apps alongside an optional **Live TV** tile (toggle under **Settings → Apps & Live TV → Live TV on Home**) and **All apps**. Hold **OK** on an app on Home or in All apps to pin, unpin, move, hide, or open App info. Use **Change order** in All apps to sort a group manually (shared across profiles).
- **Clock menu:** Go **Up** from **More info** to the clock and press **OK** to choose what shows there: **Date** (off by default), **Weather**, **Song at the top** and **24-hour clock**.
- **Hold OK on Home's buttons:** The **profile picture** switches to the other profile (or lists the names when there are three or more), **Search** starts listening straight away, **HDMI** goes to the input you last picked in Vesper, and **All apps** offers the last app you opened that isn't on the Cinema Dock.
- **Quick menu:** Hold **OK** on the Settings gear on Home for **Turn off**, **Sleep timer**, **Wi-Fi**, **Sound**, **Bluetooth**, **Night dim**, **Recent apps**, and system settings. **Night dim** makes Home about a quarter darker until the morning, also after a film; the TV guide, Settings and other apps keep their own brightness. Unsupported items are hidden automatically ([What works on each TV](../README.md#what-works-on-each-tv)).
- **Shelves:** On Cinema Dock, pressing **Down** opens one shelf at a time (a small label underneath shows the next shelf). **Up** steps back, **Back** returns straight to the dock, and each shelf remembers your position until you return to the dock. Turn off **Settings → Home & ambient → One shelf at a time** so **Down** opens every populated shelf together. Classic layout always shows all rows at once.
  - **Continue watching:** Pulls progress from Nuvio, VesperTV, Jellyfin apps (Wholphin, Moonfin, Zerk Play) and other Android Watch Next apps (saved-only watchlist items stay in their own app). Resumes in the source app and shows time left or percent watched. Nuvio titles load full-size TMDB backdrops when you have a TMDB key; other apps use the art they provide. Hold **OK** on a card to hide it, or filter apps under **Settings → Apps & Live TV → Apps that fill in**.
  - **Watchlist / For you:** Your saved titles alongside local **For you** recommendations generated on your TV from what you watch and save. You can also add up to 3 movie/series lists from **Stremio-compatible add-ons** (up to 30 titles each) under **Settings → Spotlight & feeds → Lists from add-ons**. When an add-on has more, its list ends with **See all**, which opens it as a page of posters (up to 500 titles).
  - **22 streaming services:** Browse Top 10, popular, new and top-rated rows by service and region (for discovery only; no subscriptions or streams included).
- **Details & people:** Logo, rating, synopsis, trailers, collection order (**More from \<collection\>**), **More like this**, regional release/air dates, **Open with…** (Nuvio forks, Stremio, [VesperTV](../README.md#with-vespertv)), and full cast/director filmographies.
- **Search:** Voice (remote microphone) or keyboard search across movies, shows, people, and installed apps.

<p align="center">
  <img src="../screenshots/v6-for-you.jpg" alt="For you picks alongside the Watchlist, built on the TV itself" width="100%">
  <br>
  <sub><b>For you.</b> On-device recommendations generated from your Watchlist and Continue watching.</sub>
</p>

## Look and feel

- **Interface size:** Pick **Compact**, **Normal** or **Large** under **Settings → Home & ambient → Interface size** to scale text, cards and the dock across every screen (titles and outer margins stay fixed; Large requires Cinema Dock).
- **8 glass themes:** Ember, Veil, Aurora, Haze, Glacier, Bloom, Mono and Gilded, with optional backdrop tinting (**Settings → Look & feel → Colours from artwork**).
- **Finish:** Choose **Frost** (dark glass), **Crystal** (clear glass; bends the backdrop at the edges on Android 10+) or **Basalt** (matte dark stone) per profile under **Settings → Look & feel → Finish**.
- **Atmosphere, Ambient & timers:** Optional effects (Live Weather, Special Days, Christmas, Storm, Cosy, Cinema Night, Autumn), **Evening mode** after sunset (also in the TV screensaver), in-app **Ambient mode** (**Settings → Home & ambient → Ambient mode after**; **OK** over Home opens Details, while **OK** over another app wakes the TV; your remote's music buttons go to the app that's playing and Ambient stays up; a movie or show that comes around again can show another clean TMDB backdrop), system screensaver (**Settings → Home & ambient → TV screensaver**; Amazon's Ambient Experience overrides this on Fire TVs that have it), **Sleep timer** (bottom of Settings, or hold **OK** on Home's gear for a specific clock time), and daily **Bedtime** under **Settings → Device & remote**.
- **Custom wallpapers:** Upload up to 20 images via **Phone setup & backup (QR)**, then pick **Settings → Look & feel → Backdrop**.
- **Icon packs:** Apply compatible Android icon packs (ADW/Nova format) under **Settings → Look & feel → Icon pack**. Custom phone-uploaded icons keep priority.
- **Welcome animation:** Short 5-second starry intro on startup that ends with its star landing on **All apps** (skip with any button except volume/mute; toggle under **Settings → Look & feel → Welcome animation**).
- **Focus & Reduced motion:** Smooth gliding focus ring that stays on your card across refreshes, with a light in the artwork's colour that runs around it once on the Cinema Dock, **More info** and the top bar. Enable **Settings → Look & feel → Reduced motion** (per profile) to disable the gliding ring, that light, card zoom, shelf slides, smooth scrolling, and backdrop drift.
- **Auto-contrast over bright art:** Adds a soft shade only behind the title or clock when the backdrop is bright there, on Home and in Ambient.
- **Song at the top:** Under **Settings → Home & ambient → Song at the top**, show what's playing as **Song and artist**, **With the cover** or **Only the cover**, in the clock capsule on Home and as a quiet line in Ambient (off by default; needs Android's Notification access, see [Help & privacy](help-and-privacy.md#privacy); not on Fire TV).
- **Low-memory TVs:** On Fire TV Sticks and other low-RAM devices, Home frees backdrop/poster bitmaps while another app is open, prioritizes visible cards, and keeps backdrop images in their own share of the cache so they don't push posters out.
- **Settings & Search settings:** Two-panel layout with 6 pages (**Look & feel**, **Home & ambient**, **Spotlight & feeds**, **Apps & Live TV**, **Device & remote**, **Backup & updates**) plus **Profiles** on top and a system settings shortcut at the bottom. Per-profile options show a small name badge when multiple profiles exist. Rows that don't apply to your setup are hidden. Use **Search settings** (voice or keyboard) to jump straight to any option. **Settings → Backup & updates → What's new** shows the new things in this version one by one.
- **Languages:** Follows your TV's language across Dutch, French, German, Italian, Spanish, Portuguese (Brazil) and Polish, otherwise English. If a translation reads wrong, [open an issue](https://github.com/KC900/vesper-home/issues). Titles and descriptions follow **Content language**.

<p align="center">
  <img src="../screenshots/v6-welcome.jpg" alt="The starry Vesper welcome when the TV turns on" width="100%">
  <br>
  <sub><b>Welcome animation.</b> Brief startup intro that fades into Home after about five seconds.</sub>
</p>

<p align="center">
  <img src="../screenshots/v8-settings.jpg" alt="Settings on its Look &amp; feel page, with the pages on the left and Search settings at the top" width="100%">
  <br>
  <sub><b>Settings.</b> Six pages on the left, controls on the right, and Search settings at the top.</sub>
</p>

## Profiles and backups (optional)

- **Family profiles:** Add people under **Settings → Profiles**. Each profile has its own Watchlist, **For you** picks, Continue watching, Live TV favourites, theme, atmosphere, finish, content language, and spotlight settings (marked with a small name badge in Settings). Everything else (TMDB key, content region, weather, player app, playlist, add-ons, installed apps) is shared. Switch from the avatar beside Search or enable **Ask who's watching on wake**.
- **Independent from player profiles:** Switching profiles in Vesper doesn't change the profile inside Nuvio or another player app.
- **Avatars:** Pick a colour and initial, one of 24 built-in avatars, or upload a photo from your phone (stored locally on the TV).
- **Continue watching ownership:** New titles attach to whoever was active, and titles opened by two people appear on both rows. Older pre-profile titles stay shared until sorted (hold **OK** on a card for **Not mine**, **It's \<name\>'s**, or **Show for everyone**).
- **Backup & restore:** Save settings, profiles, watchlists, Live TV favourites, and avatar photos to a single file on your phone via **Settings → Backup & updates → Phone setup & backup**, and restore it on the same or another TV. Keys and private links are excluded unless you opt in (with optional AES-256 passphrase encryption). Custom wallpapers and the TV-only **Hide setup checklist** toggle stay out of backups.

<p align="center">
  <img src="../screenshots/v5-avatars.png" alt="Avatar chooser with built-in icons and phone photos" width="100%">
  <br>
  <sub><b>Avatars.</b> 24 built-in icons, initials, or a photo uploaded from your phone.</sub>
</p>

## NVIDIA Shield controls

- **Home button:** With **Vesper Home button** enabled in Accessibility (never reads the screen), single-press opens Vesper, double-press opens recent apps, and hold opens All apps. On Android 13+, [unlock it once with your phone](help-and-privacy.md#unlock-the-home-button-with-your-phone).
- **Remote buttons:** Under **Settings → Device & remote → Remote buttons**, remap spare keys to any app, **All apps**, **Live TV**, Vesper settings, **Vesper Home**, or disable them (works inside any app). Core keys (Home, Back, D-pad, OK, volume, mute, power) stay untouched. Requires **Vesper Home button** (see [What works on each TV](../README.md#what-works-on-each-tv) for Fire TV).
- **Netflix button kill switch:** **Disable Netflix button** under **Settings → Device & remote → Remote buttons** **also disables the Netflix app** while enabled (sign-in and data stay intact; turning it off brings Netflix back). Leave it off if you use Netflix.
- **Storage & device tweaks:** Under **Settings → Device & remote → TV tweaks & storage**, view free space, run **Clear app caches** (keeps you signed in), inspect **Biggest apps**, enable **Ad & tracker blocking** (NextDNS; if the TV already uses another private DNS, Vesper names it and asks before replacing it), change **Animation speed**, or turn off **Google TV recommendations**. Below it, **Uninstall Vesper** restores Google's launcher cleanly.

> [!NOTE]
> System-level tweaks (**Disable Netflix button**, **Ad & tracker blocking**, **Animation speed**, **Clear app caches**) require **Network debugging**. NVIDIA Shield and most Android TV boxes have it; Google TV devices with only Wireless debugging don't.

## More screens

<details>
<summary><b>Streaming services, cast pages, search, All apps and Live TV</b></summary>

<br>

<p align="center">
  <img src="../screenshots/v4-service.png" alt="A streaming service page with popular and top-rated rows" width="100%">
  <br>
  <sub><b>Streaming services.</b> New releases, popular picks and Top 10 where available.</sub>
</p>

<p align="center">
  <img src="../screenshots/v4-person.png" alt="A cast and director page with bio and filmography" width="100%">
  <br>
  <sub><b>Cast and directors.</b> Short bio and full filmography.</sub>
</p>

<p align="center">
  <img src="../screenshots/v4-search.png" alt="Search across films, series, people and installed apps" width="100%">
  <br>
  <sub><b>Search.</b> Voice or keyboard search across movies, shows, people and apps.</sub>
</p>

<p align="center">
  <img src="../screenshots/v4-all-apps.png" alt="All apps grouped by category with Cinema Dock order strip" width="100%">
  <br>
  <sub><b>All apps.</b> Grouped by category, with hide, pin, and dock sorting.</sub>
</p>

<p align="center">
  <img src="../screenshots/v5-livetv.png" alt="Optional Live TV guide with live channel preview" width="100%">
  <br>
  <sub><b>Live TV (optional).</b> Channel guide with live muted previews.</sub>
</p>

</details>

## Live TV (optional)

Live TV is completely optional and can be hidden under **Settings → Apps & Live TV → Live TV on Home**. To launch another TV app instead, set **Settings → Apps & Live TV → Live TV opens → Another app…** (this also changes what a remapped **Live TV** remote button opens).

- **Free public channels:** [`livetv-addon/`](../livetv-addon/README.md) is a small Cloudflare Worker you can self-host for public channels, EPG guides, an overlay guide while watching, and Home tile previews.
- **Custom M3U playlist:** Add your M3U/M3U8 URL (and optional XMLTV guide) under **Settings → Backup & updates → Phone setup & backup → Advanced (Live TV & NextDNS) → My playlist**. Channels show up in the guide as **My playlist** with your groups, favourites, zapping, and Home tile previews.

<details>
<summary><b>How My playlist works</b></summary>

<br>

- **Links:** Supports M3U and M3U8. Leave the guide URL blank to use the `url-tvg` / `x-tvg-url` defined inside the playlist. Local network servers (Threadfin, xTeVe, Tvheadend, `192.168.x.x:port/…`) don't need `http://`. Saving a new playlist replaces the old one and its guide link.
- **Live channels only:** VOD movies and series (`/movie/`, `/series/`, `.mkv`, `.avi`) are skipped. Supports up to 20,000 channels; multiple streams for the same channel appear under **Try another link**.
- **Headers:** Supports `#EXTVLCOPT:http-user-agent` / `http-referrer`, matching `#EXTINF` attributes, and Kodi-style `link|User-Agent=…&Referer=…`.
- **EPG guide:** Streams plain or gzipped XMLTV files (even hundreds of MB) once a day and keeps ~30 hours for your channels.
  - Matches on `tvg-id` first, then channel name (`One.be` also matches `One.be@HD` and `One.be@SD`). Unmatched channels show "No TV guide".
  - Interrupted downloads retry a few hours later (then the next day if they fail again).
- **Reloads:** Reloads daily, 30 minutes after a failed download, or on demand via **Settings → Apps & Live TV → My playlist → Reload now**. If a reload fails, Settings shows why while your saved channels keep working.
- **Playback:** Uses Android's built-in player.
  - HLS (`.m3u8`) works best and automatically picks the sharpest stream variant. Non-HLS links (`.ts`, Xtream `/live/…`) go straight to the player without opening an extra connection first.
  - Guide and Home tile previews use one active connection. If your provider allows only one connection, close other players first.
  - If `.ts` streams don't play well, ask your provider for the HLS/m3u8 link format.
- **Privacy:** Playlist URLs usually contain your login. They stay in Vesper's private storage, are never logged, and only show the channel count after saving. Android cloud backup is disabled for Vesper (though full device-to-device transfers may still copy app data). Remove anytime via **Settings → Apps & Live TV → My playlist → Remove from this TV**.
- Vesper doesn't bundle, recommend, or configure any playlists or providers.

</details>

- **Stremio-compatible TV add-ons:** Paste a Nuvio or Stremio-compatible `manifest.json` link under **Phone setup & backup (QR) → Add-ons** (neither app needs to be installed). Channel lists show up under **My add-ons** in the guide.

<details>
<summary><b>How Stremio-compatible add-ons work</b></summary>

<br>

- **Picking lists:** Go to **Settings → Spotlight & feeds → Lists from add-ons** (or select **Pick its lists for the Watchlist shelf** inside an add-on's menu).
- **Shared across TV:** Add up to 6 add-ons TV-wide (Nuvio and Stremio-compatible links work without either app installed). `tv` catalogues go to Live TV; movie and series lists can be picked per profile for the Watchlist shelf (up to 30 cards per list). Stream-only add-ons aren't saved.
- **Channels:** Loaded page by page (up to 3,000 per list) and cached locally with the add-on's groups as categories. A refresh that fails or returns fewer channels keeps the previously saved list in place.
- **Guide & playback:** Fetches EPG data from each channel's `meta` (`videos`) for focused and nearby channels. Stream URLs fetch on tune (HTTP/HTTPS with add-on headers) and cache for 10 minutes.
- **Configured links:** Add-ons that require configuration first must be configured on their own page; paste the final `manifest.json` link from their **Install** or **Copy link** button.
- **Reloads & health:** Manifests refresh daily. Under **Settings → Spotlight & feeds → Add-ons** you can reload or remove an add-on right away, and selecting one shows when it last worked or what failed, based on normal usage (no background checks).
- **Privacy:** Add-on links can contain an API key or password. They stay in private storage, are never logged or shown again after saving, and stay out of backups unless you opt in to include secrets. Saved Watchlist items resolve via TMDB so private add-on artwork URLs aren't written into backups.

</details>
