# Vesper Home · Features and Live TV

A full guide to what Vesper Home 1.7.1 includes on your TV. Return to the [README](../README.md), or see [Help and privacy](help-and-privacy.md) and [Build and tools](build-and-tools.md).

## Home

- **Spotlight:** trending, new and popular films and series full screen, with official title logos and “Because you watched…” picks. Set a content region (*Auto* uses the country your TV is in) and it also shows local releases and titles made in your country. **New at home** marks films that came out to stream or buy in your region in the last 45 days. A speed you choose in **Settings → Spotlight & For you → Change title every** holds day and night; if you’ve never picked one, Evening mode slows the default from 12 s to 20 s after sunset.
- **Cinema Dock:** up to 10 of your apps, an optional **Live TV** tile (switch it off under **Settings → Live TV → Live TV on Home**) and **All apps**. Long-press an app on Home or in All apps to pin, unpin, move, hide or open its App info.
- **Shelves** (press Down from the dock):
  - **Continue watching** from Nuvio, Jellyfin apps (Wholphin, Moonfin, Zerk Play) and other Watch Next apps. It resumes in the app each card came from and shows the time left, or how much you’ve watched when that’s all the app shares. Long-press a card to hide it, or choose which apps may fill in under **Settings → Apps & sources → Apps that fill in**.
  - **Watchlist / For you:** your saved titles, alongside on-device **For you** recommendations built on your TV from what you save and watch. Add up to 3 film or series lists from your **Stremio-compatible add-ons** as extra sides of this shelf, with up to 30 titles each. Pick them under **Settings → Apps & sources → Lists on the Watchlist shelf** or **Settings → Spotlight & For you → Lists from add-ons**.
  - **22 streaming services**, with rows such as Top 10, popular, new and top rated (these vary by service and region). A streaming catalogue here helps you browse and discover titles; it does not include a subscription or supply streams.
- **Details and people:** logo, rating, synopsis, trailers, More like this, **Open with…** (Nuvio forks or Stremio), and cast and director pages with their full filmography. A film in a collection starts More like this with **More from \<collection\>**, in order, and one short date note says when a title is (or was) out at home or in cinemas in your region, or when the next episode airs.
- **Search:** by voice (your remote’s microphone) or keyboard, across films, series, people and your installed apps.

<p align="center">
  <img src="../screenshots/v6-for-you.jpg" alt="For you picks alongside the Watchlist, built on the TV itself" width="100%">
  <br>
  <sub><b>For you.</b> On-device recommendations from what you save and watch, put together on the TV itself.</sub>
</p>

## Look and feel

- **8 glass themes:** Ember, Veil, Aurora, Haze, Glacier, Bloom, Mono and Gilded — optionally tinted by the artwork (**Settings → Layout & weather → Colours from artwork**).
- **Atmosphere and lighting:** subtle effects (Live Weather, Special Days, Christmas, Storm, Cosy, Cinema Night or Autumn), **Evening mode** after sunset, **Ambient mode** while Vesper Home is open (**Settings → Device & storage → Ambient mode after**; **OK** opens the film on screen) or over any app as the TV’s own screensaver (**Settings → Device & storage → TV screensaver**; a Fire TV with Amazon’s Ambient Experience keeps Amazon’s), and a **Sleep timer** at the bottom of Settings.
- **Your own wallpapers:** upload up to 20 pictures from your phone via **Phone setup (QR)**, then each profile picks **Settings → Look & theme → Backdrop**.
- **Icon packs:** a compatible Android icon pack app (ADW / Nova format) re-skins your apps on Home and in All apps (**Settings → Apps & sources → Icon pack**). Custom icons uploaded from your phone still come first.
- **Welcome animation:** a short starry sky with Vesper’s evening star when the TV turns on, fading into Home by itself after about five seconds. Any button except volume and mute skips it. Turn it off in **Settings → Layout & weather → Welcome animation**.
- **Calm focus and Reduced motion:** on the shelves, one ring glides from card to card and stays on your card when Home refreshes. **Settings → Look & theme → Reduced motion** (per profile) makes focus and pictures change in place: no gliding ring, card zoom, sliding shelves, smooth row scrolling or drifting backdrop.
- **Readable over bright art:** a soft extra shade fades in only where the backdrop is bright behind the title or the clock.
- **Light on low-memory TVs:** on Fire TV Sticks and other low-memory TVs, Home lets go of its pictures while you watch something. Visible cards load first, and backdrops have their own share of the picture cache.
- **Two-panel Settings and Search settings:** personal settings come first (**Look & theme**, **Spotlight & For you**), followed by shared TV settings (**Profiles**, **Layout & weather**, **Apps & sources**, **Live TV**, **Device & storage**, **Backup & updates**). **Search settings** at the top (or your remote’s Search key) finds any setting as you type or speak its name and jumps straight to it. Over Home, Settings rests on a softly blurred and dimmed picture of Home, and the TV’s own settings are one press away at the foot of the left column.
- **Your language:** Vesper follows the TV’s language: Dutch, French, German, Italian, Spanish, Portuguese (Brazil) or Polish, otherwise English. Translated with AI and checked by two independent AI reviews. Titles and descriptions still come in your **Content language**.

<p align="center">
  <img src="../screenshots/v6-welcome.jpg" alt="The starry Vesper welcome when the TV turns on" width="100%">
  <br>
  <sub><b>Welcome animation.</b> A starry sky when the TV turns on, fading into Home by itself after five seconds.</sub>
</p>

<p align="center">
  <img src="../screenshots/v6-settings.jpg" alt="Two-panel Settings with Search settings at the top" width="100%">
  <br>
  <sub><b>Settings.</b> Categories on the left, controls on the right, and Search settings at the top.</sub>
</p>

## Profiles and backups (optional)

- **Who’s watching?** Add the people in your home under **Settings → Profiles**. Each person gets their own Watchlist, on-device **For you** picks, Continue watching, Live TV favourites, theme, atmosphere, content language and spotlight settings (shown in Settings under **For \<name\>**). Everything under **This TV** (TMDB key, content region, weather, player app, playlist, add-ons and installed apps) stays shared. Switch from the avatar beside Search, or turn on **Ask who’s watching on wake**.
- **Separate from your player’s profiles:** Vesper’s profiles live inside the launcher. Switching profiles in Vesper does not switch profiles inside Nuvio or another player.
- **Avatars:** a colour and initial, one of 24 built-in avatars, or a photo uploaded from your phone (kept on the TV).
- **Continue watching per person:** a new title belongs to whoever was watching, and a title two people open shows on both rows. Titles watched before adding profiles stay on everyone’s row until sorted — hold OK on a card for **Not mine**, **It’s \<name\>’s** or **Show for everyone**.
- **Backup & restore:** save all settings, profiles, watchlists and avatar photos to your phone as a single file, and restore them on this TV or a new one, through **Settings → Backup & updates → Phone setup & backup**. Your TMDB key, NextDNS key, private playlist links and add-on links stay out of the file unless you tick them in; an optional passphrase locks secrets inside the file (AES-256, asked for on the phone page when restoring). Wallpapers and the TV-only **Hide setup checklist** switch stay out of backups.

<p align="center">
  <img src="../screenshots/v5-avatars.png" alt="Avatar chooser with built-in icons and phone photos" width="100%">
  <br>
  <sub><b>Avatars.</b> 24 built in, or a photo uploaded from your phone.</sub>
</p>

## NVIDIA Shield controls

- **A Home button that behaves:** with **Vesper Home button** on in Accessibility (it never reads the screen), single-press opens Vesper, double-press opens recent apps and hold opens All apps.
- **Remote buttons:** **Settings → Device & storage → Remote buttons** gives a spare button an app, **All apps**, **Live TV**, Vesper’s settings, **Vesper Home** or nothing at all, whatever app is open. Home, Back, the arrows, OK, volume, mute and power always keep their job. It needs **Vesper Home button**; a Fire TV doesn’t list that service in its settings (see [What works on each TV](../README.md#what-works-on-each-tv)).
- **Netflix button kill switch:** **Settings → Device & storage → Disable Netflix button** **disables the Netflix app too** while it is on (your sign-in and app data stay, and switching it off brings Netflix back). Leave it off if you still watch Netflix.
- **Storage page:** free space, **Clear app caches** (keeps you signed in), and **Show biggest apps**.
- **TV tweaks:** **Ad & tracker blocking** (NextDNS), **Animation speed**, **Google TV recommendations** off, and **Uninstall Vesper** to return cleanly to Google’s home screen.

> [!NOTE]
> Device tweaks that change system settings (**Disable Netflix button**, **Ad & tracker blocking**, **Animation speed**, **Clear app caches**) need **Network debugging**. NVIDIA Shield TV and most Android TV boxes have it; Google TV devices with only Wireless debugging do not.

## More screens

<details>
<summary><b>Streaming services, cast pages, search, All apps and Live TV</b></summary>

<br>

<p align="center">
  <img src="../screenshots/v4-service.png" alt="A streaming service page with popular and top-rated rows" width="100%">
  <br>
  <sub><b>Streaming services.</b> New releases, popular picks and, where available, a Top 10.</sub>
</p>

<p align="center">
  <img src="../screenshots/v4-person.png" alt="A cast and director page with bio and filmography" width="100%">
  <br>
  <sub><b>Cast and directors.</b> A short bio and their filmography.</sub>
</p>

<p align="center">
  <img src="../screenshots/v4-search.png" alt="Search across films, series, people and installed apps" width="100%">
  <br>
  <sub><b>Search.</b> By voice or keyboard, across films, series, people and your apps.</sub>
</p>

<p align="center">
  <img src="../screenshots/v4-all-apps.png" alt="All apps grouped by category with Cinema Dock order strip" width="100%">
  <br>
  <sub><b>All apps.</b> Grouped by category, with hide, pin and dock order.</sub>
</p>

<p align="center">
  <img src="../screenshots/v5-livetv.png" alt="Optional Live TV guide with live channel preview" width="100%">
  <br>
  <sub><b>Live TV (optional).</b> A TV guide with live previews.</sub>
</p>

</details>

## Live TV (optional)

Live TV is completely optional and can be hidden from Home under **Settings → Live TV → Live TV on Home**. Watch TV in another app? **Settings → Live TV → Live TV opens** sends the Live TV tile, and a remote button set to Live TV, to that app instead.

- **Free public channels:** [`livetv-addon/`](../livetv-addon/README.md) is a small Cloudflare Worker you host yourself. It brings public channels from community-maintained sources, with a full TV guide, an overlay guide while watching, and a live preview behind the Home tile.
- **Your own playlist:** have an IPTV subscription or your own M3U list? Add its link under **Settings → Backup & updates → Phone setup & backup → Advanced → My playlist**, with an optional XMLTV guide link. Its channels appear in the guide as **My playlist**, with your groups as categories, favourites, zapping and the Home tile’s “On now” preview.

<details>
<summary><b>How My playlist works</b></summary>

<br>

- **Links:** M3U / M3U8. Leave the guide link blank to use the `url-tvg` / `x-tvg-url` guide named inside the playlist. A server on your own network (Threadfin, xTeVe, Tvheadend, `192.168.x.x:port/…`) can be typed without `http://`. A new playlist link replaces the old one and the guide link that went with it.
- **Live channels only:** films and series (`/movie/` and `/series/` links, `.mkv` / `.avi` files) are left out. Up to 20,000 channels. Several links for one channel become **Try another link**.
- **Headers:** `#EXTVLCOPT:http-user-agent` / `http-referrer` (or the same names as `#EXTINF` attributes) and Kodi-style `link|User-Agent=…&Referer=…` are passed on to the stream.
- **Guide:** plain or gzipped XMLTV, even hundreds of MB, is read as a stream once a day. Only your channels’ next ~30 hours are kept.
  - Channels match on `tvg-id`, else on their name; a guide’s `One.be` also fills `One.be@HD` and `One.be@SD`. Channels without a match say “No TV guide”.
  - A guide that breaks off is tried again a few hours later (if it breaks off again, the next day).
- **Reloads:** the list and guide reload daily, 30 minutes after a failed download, or right away with **Settings → Live TV → My playlist → Reload now**. If a reload fails (an expired subscription, say), that row says why and the saved channels keep working.
- **Playback:** Android’s built-in player, like the free channels.
  - HLS (`.m3u8`) works best, and Vesper picks its sharpest variant. Other links (`.ts`, Xtream `/live/…`) go straight to the player with no extra connection first.
  - The guide and the Home tile play a muted preview of the focused channel, which uses a connection. On a one-connection subscription, close other players first.
  - If a provider’s `.ts` links don’t play, ask it for the HLS / m3u8 version of your link.
- **Privacy:** playlist links usually contain your login.
  - The link stays on the TV in Vesper’s private storage and is never logged. Android’s backup is off for Vesper, but a full device-to-device transfer may still copy app data.
  - After saving, Settings and the phone page only show the channel count.
  - **Settings → Live TV → My playlist → Remove from this TV** deletes it.
- Vesper does not ship, recommend or configure any lists or providers.

</details>

- **Stremio-compatible TV add-ons:** paste an add-on’s link (ending in `manifest.json`) under **Phone setup (QR) → Add-ons**. No Stremio app is needed. Each channel list appears under **My add-ons** in the guide.

<details>
<summary><b>How Stremio-compatible add-ons work</b></summary>

<br>

- **Pick lists from either page:** choose **Settings → Apps & sources → Lists on the Watchlist shelf**, or **Settings → Spotlight & For you → Lists from add-ons**. An add-on’s own menu also offers **Pick its lists for the Watchlist shelf** when it has film or series lists.
- **One list for both uses:** up to 6 add-ons, shared by the whole TV. Channel lists (catalogues of type `tv`) go to Live TV; film and series lists can be picked per profile for the Watchlist shelf, with up to 30 cards per list. Stremio and Nuvio add-on links work here without either app installed. An add-on that has neither (a stream-only add-on) isn’t saved.
- **Channels:** read page by page (up to 3,000 per list) and saved on the TV, with the add-on’s groups as categories. A list that only answers per group is read group by group. A reload that fails or comes back with fewer channels keeps the ones saved last time.
- **Guide:** from the add-on’s `meta` for each channel (its `videos` with start and end times), loaded for the channel in focus and the next few.
- **Playback:** the add-on’s `stream` links are fetched when you tune in and reused for 10 minutes (an add-on’s links often expire). `http(s)` links only, with the add-on’s request headers.
- **Links that need setting up:** an add-on whose manifest says it must be configured first is refused; set it up on its own page and paste the link its **Install** or **Copy link** button gives.
- **Reloads:** each add-on’s manifest is read again once a day; **Settings → Apps & sources → Add-ons** reloads or removes one right away.
- **Health:** the same page says how many add-ons had a problem, and an add-on’s menu shows when it last worked or what went wrong (and whether saved lists stood in). It comes from requests Vesper makes anyway: nothing is checked in the background.
- **Privacy:** add-on links can hold an API key or password. They stay in Vesper’s private storage, are never logged, aren’t shown again after saving (Settings and the phone page only show the add-on’s name), and stay out of backups unless you include secrets. A title you save from an add-on list is looked up on TMDB first; pictures from the add-on’s own servers (rating posters, say, whose links can hold your key) aren’t saved with it, as your Watchlist is part of every backup.

</details>
