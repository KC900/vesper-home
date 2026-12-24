<div align="center">

<img src="screenshots/v6-spotlight.webp" alt="Vesper Home showing full-screen movie artwork above a small app dock" width="100%">

<br>

# Vesper Home

A home screen for Android TV, Google TV and NVIDIA Shield.<br>
No ads, no tracking, no Vesper account.

<br>

[**Download latest APK**](https://github.com/KC900/vesper-home/releases/latest) &nbsp;·&nbsp; Downloader code: **`4975548`**

<sub>[Watch 1-minute demo](https://raw.githubusercontent.com/KC900/vesper-home/main/screenshots/vesper-1.6.0.mp4) (15 MB) &nbsp;·&nbsp; [Install & setup](#install) &nbsp;·&nbsp; [Changelog](CHANGELOG.md)</sub>

</div>

<br>

Vesper Home runs on Android TV 8+, Google TV and NVIDIA Shield, with full-screen movie artwork and a small app dock along the bottom. Press **OK** on a movie or show in Spotlight, Search, or Watchlist to open its details page, then launch it in [Nuvio](https://nuvio.tv), Stremio or [VesperTV](https://github.com/NoXqc/VesperTV) using your own sources (Continue watching cards normally resume straight in the app they came from). Vesper hosts no video: films and shows open in your player app, and Vesper can play Live TV from the guide or your own sources.

You can test it as a normal app first before replacing your TV's Home screen. Add a free [TMDB API key](https://www.themoviedb.org/settings/api) for film artwork and details.

[Live TV & lists](#make-it-yours) &nbsp;·&nbsp; [With VesperTV](#with-vespertv) &nbsp;·&nbsp; [Discovery & playback](#movie-night) &nbsp;·&nbsp; [Apps & TV controls](#apps-and-tv-controls) &nbsp;·&nbsp; [Privacy](docs/help-and-privacy.md#privacy)

<br>

<p align="center">
  <img src="screenshots/v8-browse.jpg" alt="Watchlist shelf at the bottom of Home with Dune: Part Two in focus and its backdrop behind it" width="100%">
  <br>
  <sub><b>Browse one shelf at a time</b> (or toggle them all back on in Settings). Highlighting a title brings up its backdrop.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-details.jpg" alt="Details page for Dune: Part Two showing cast, More from Dune and More like this" width="100%">
  <br>
  <sub><b>Details & filmographies.</b> Select a director or cast member to see their other movies and shows.</sub>
</p>

<br>

<a id="install"></a>
<a id="set-up-your-tv"></a>
## Install & setup

Vesper matches your TV's language (English, Dutch, French, German, Italian, Spanish, Portuguese (Brazil) and Polish).

<a id="on-the-tv-recommended"></a>

1. On your TV, enter **`4975548`** in **Downloader by AFTVnews** to install, or grab `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest).
2. Open **Vesper Home** and pick **Open setup checklist**. Add a free [TMDB API key](https://www.themoviedb.org/settings/api) by scanning the QR code with a phone on the same Wi-Fi, pressing **Type TMDB key on TV**, or [setting up from a computer](docs/help-and-privacy.md#install-from-a-computer).
3. From the checklist, you can also set Vesper as your **Default home app**, turn on **Vesper Home button** in Accessibility, and allow **Continue watching access**. You can reopen the checklist anytime under **Settings → Backup & updates → Setup checklist** (or go straight to **Settings → Device & remote → Home screen & button**).
4. Ambient mode is off by default. If you want the UI to fade out when idle, pick a timer under **Settings → Home & ambient → Ambient mode after**.

**Good to know:**
- **Android 13+:** Android locks the sideloaded **Vesper Home button** Accessibility service by default (choosing the default launcher is a separate step). If your TV has **Wireless debugging** and Wi-Fi, you can unlock it from your phone without a PC: pick **With your phone** during setup or under **Settings → Device & remote → Home screen & button** ([how it works](docs/help-and-privacy.md#unlock-the-home-button-with-your-phone); if setup fails or you stop halfway, turn Wireless debugging off manually).
- **Fire TV:** Amazon locks the Home button, so open Vesper like a normal app from **Your Apps & Channels**. See [device help](docs/help-and-privacy.md#troubleshooting) if you run into trouble.
- **Uninstalling:** On Google TV or Android TV with Google's launcher, use **Settings → Device & remote → Uninstall Vesper** first so your stock launcher comes back cleanly. On Fire TV, uninstall it from the TV's app settings as usual.

<a id="what-works-on-each-tv"></a>
<details>
<summary><b>What works on each TV</b></summary>

<br>

| | Android TV and Shield | Google TV | Fire TV |
|---|---|---|---|
| Home, Search, Live TV, profiles, Settings | Yes | Yes | Yes, opened as an app |
| Vesper’s menus in your language | Yes | Yes | Yes |
| The Home button opens Vesper | Yes (Android 13+: unlock **Vesper Home button** once with your phone if the TV has Wireless debugging and Wi-Fi) | Yes (Android 13+: unlock **Vesper Home button** once with your phone if the TV has Wireless debugging and Wi-Fi) | No: Amazon keeps the Home button |
| Remote buttons with a job | Yes | Yes | Not from the TV’s settings (see below) |
| Turn off, sleep timer and Bedtime | Yes, with **Vesper Home button** (Android 9+) or Network debugging | Yes, with **Vesper Home button** on (Google TV 13+ has no Network debugging) | Not from the TV’s settings (see below) |
| Ambient as the TV’s own screensaver | Yes (pick **Vesper Ambient** in the TV’s screensaver settings) | Yes (**Use Vesper’s Ambient**, needs network debugging or ADB) | No: Amazon’s Ambient Experience shows its own. Ambient still comes on over Vesper’s Home |

**Fire TV, for advanced users:** Fire TV's Accessibility menu doesn't list Vesper's **Home button** service, and Network debugging alone can't power off a Fire TV. You can enable the service over ADB from a computer, which enables **Remote buttons** (the Home button still opens Amazon's launcher). Tested on a Fire TV Stick 4K with Fire OS 8. Turning the TV off uses the same service (Fire OS 7+) and hasn't been tested on a Fire TV yet. A Fire OS update may turn it back off.

Check your current settings first and write both answers down. These commands don't change anything:

```bash
adb shell settings get secure enabled_accessibility_services
adb shell settings get secure accessibility_enabled
```

**Does the first answer name a service,** like a screen reader? Skip the next block: it would switch that service off. Keep it in front of Vesper's with a colon between them: `adb shell settings put secure enabled_accessibility_services FIRST_ANSWER:com.vesper.home/com.vesper.home.HomeButtonService`, then `adb shell settings put secure accessibility_enabled 1`.

**Only if the first answer is `null` or empty:**

```bash
adb shell settings put secure enabled_accessibility_services com.vesper.home/com.vesper.home.HomeButtonService
adb shell settings put secure accessibility_enabled 1
```

**To undo,** put both answers back with the same `put` commands (`enabled_accessibility_services` first). If an answer was `null` or empty, run `adb shell settings delete secure` with that setting's name instead.

</details>

<a id="what-you-get"></a>
<a id="make-it-yours"></a>
## Live TV, lists & look

Add live channels, pull in lists from Stremio-compatible add-ons, set up family profiles, and tweak the layout and look of Home.

Anything that uses the phone page is under **Settings → Backup & updates → Phone setup & backup (QR)**. Just scan the code with a phone on the same Wi-Fi.

<a id="live-tv-optional"></a>
<details>
<summary><b>Live TV</b></summary>

Go to **Settings → Apps & Live TV → Open TV guide** and pick a country at the top to browse free public channels (no playlist or server required).

On the Cinema Dock, highlighting **Live TV** shows a muted live preview when available; press **OK** while the preview is playing to open that channel. While watching, press **OK** for the channel overlay or **Back** for the full guide. Hold **OK** on a channel in the guide to favourite it or try another stream link.

- **Don't see the tile?** Turn on **Settings → Apps & Live TV → Live TV on Home**.
- **Using a TV add-on?** On the phone page, paste its Nuvio or Stremio-compatible `manifest.json` link under **Add-ons** and tap **Add add-on** (no Stremio or Nuvio app needed). Its channel lists show up in the guide's country selector.
- **Prefer another Live TV app?** Set **Settings → Apps & Live TV → Live TV opens → Another app…** to Nuvio, VesperTV, or any IPTV app with its own guide. That also changes what a remapped **Live TV** remote button opens.
- **Self-hosting the [Live TV add-on](livetv-addon/README.md)?** On the phone page, open **Advanced (Live TV & NextDNS)**, enter your **Live TV add-on URL** and save. You can also add it to Nuvio via **Settings → Apps & Live TV → Install Live TV in Nuvio**.

[Full Live TV guide](docs/features.md#live-tv-optional)

</details>

<details>
<summary><b>IPTV playlist (M3U) & EPG guide</b></summary>

1. On the phone page, open **Advanced (Live TV & NextDNS)** and paste your **M3U or M3U8** link into **My playlist**.
2. Add a **Guide (XMLTV) link** if you have one, or leave it blank to use the guide URL inside the playlist. Tap **Save settings**.
3. On the TV, open the Live TV guide and pick **My playlist** in the country selector.

Playlist groups become categories in the guide. Only live channels are imported (VOD movies/series are skipped). Saving a new link replaces the old one. Keep your playlist URL private, since it usually contains your credentials.

[Playlist formats, playback and troubleshooting](docs/features.md#live-tv-optional)

</details>

<details>
<summary><b>Watchlist & add-on lists</b></summary>

Open any title and press **+ Watchlist** to save it to your profile. You can also pull in lists from Nuvio or Stremio-compatible add-ons without installing either app.

1. On the phone page, paste the add-on's `manifest.json` link under **Add-ons** and tap **Add add-on** (keep the link private, since it may contain an API key or login).
2. On the TV, go to **Settings → Spotlight & feeds → Lists from add-ons**, pick up to 3 lists for your profile, and select **Done**. When an add-on has more titles than fit on the shelf, the list ends with **See all**.
3. On Home, select **OK to switch** at the start of the Watchlist shelf to cycle between your Watchlist, For you, and your add-on lists.

If a list stops updating, go to **Settings → Spotlight & feeds → Add-ons** and select it to check when it last worked or what failed.

</details>

<details>
<summary><b>Family profiles</b></summary>

Add profiles under **Settings → Profiles**. Each person can pick an initial, one of 24 built-in avatars, or upload a photo from their phone. Switch from the avatar icon next to Search, or turn on **Ask who's watching on wake**.

Profiles keep separate Watchlists, For you picks, Continue watching rows, Live TV favourites, themes, and content languages. Switching profiles in Vesper doesn't change the active profile inside your player app.

<p align="center">
  <img src="screenshots/v5-profiles.png" alt="Who's watching? profile picker on Vesper Home" width="100%">
</p>

</details>

<details>
<summary><b>Layouts, themes & wallpapers</b></summary>

- **Cinema Dock or Classic:** Turn off **Settings → Home & ambient → Cinema Dock layout** to use Classic (all rows visible at once). On Cinema Dock, pressing **Down** shows one shelf at a time; turn off **One shelf at a time** if you'd rather open all shelves together. You can also put apps first, show titles/years on posters, or adjust screen margins if your TV crops the edges.
- **Themes & motion:** Pick from 8 glass themes in **Settings → Look & feel**, and optionally turn on **Colours from artwork** to tint the UI to the current backdrop. **Reduced motion** disables the drifting backdrop, card zoom, and gliding focus ring.
- **Finish:** Under **Settings → Look & feel → Finish**, choose between **Frost** (dark glass), **Crystal** (clear glass; bends the backdrop along the edges on Android 10+) and **Basalt** (matte dark stone).
- **Interface size:** Under **Settings → Home & ambient → Interface size**, choose **Compact**, **Normal** or **Large** (Large requires Cinema Dock).
- **Custom wallpapers:** Upload up to 20 images from your phone, then pick **Settings → Look & feel → Backdrop → Your wallpapers**. Uploaded wallpapers are shared across profiles.
- **Icons:** Apply an **Icon pack** under **Settings → Look & feel**, or upload individual custom icons from your phone (including for Live TV, All apps, and Settings).

[More appearance options](docs/features.md#look-and-feel)

</details>

<a id="movie-night"></a>
## Discovery, playback & sleep timer

Search across movies, shows, people and apps, browse 22 streaming catalogues, resume what you were watching, and set timers or Ambient mode.

<details>
<summary><b>Search & streaming catalogues</b></summary>

Use voice or keyboard **Search** to find movies, shows, actors, directors, and installed apps. Clicking any actor or director opens their filmography.

- **Streaming services:** Browse 22 service catalogues (rows like Top 10 and new releases depend on service and region). Hold **OK** on a service tile to pin it to the front or hide it.
- **Details:** Shows trailers, age ratings, regional release dates (or next episode air dates), collection order, and similar titles.

Vesper is for browsing and discovery; you bring your own player app and sources.

</details>

<details>
<summary><b>Spotlight, language & region</b></summary>

Under **Settings → Spotlight & feeds**, choose movies, series or both, set a minimum rating, and adjust rotation timing. **Change title every** controls how fast Spotlight cycles while **More info** is focused; **New titles every** refreshes the pool on fixed clock intervals (e.g. every 6 hours at 0:00, 6:00, 12:00, 18:00).

**Titles from** lets you feed Spotlight from **Vesper's picks**, **Continue watching**, your **Watchlist**, or a movie/series add-on list. Custom lists appear in their own order (skipping duplicates and titles without artwork), without rating/type filters or For you mixed in, falling back to **Vesper's picks** if empty.

- **Content language** is per profile and sets TMDB titles and descriptions where available.
- **App menus** follow your TV's system language (English, Dutch, French, German, Italian, Spanish, Portuguese (Brazil) or Polish). If a translation reads weirdly, [open an issue](https://github.com/KC900/vesper-home/issues).
- **Content region** (**Settings → Spotlight & feeds → Content region**) is TV-wide and controls local release dates, service catalogues, and **New at home** digital releases.

</details>

<details>
<summary><b>Continue watching & For you</b></summary>

**Continue watching** pulls progress from apps that publish to Android TV's Watch Next. Select a card to resume in the app it came from. Hold **OK** to hide a title, or (with profiles enabled) assign it to someone else or **Show for everyone**.

**For you** builds local recommendations on your TV based on your Watchlist and Continue watching. Hold **OK** on any pick to mark **Not interested**. Under **Settings → Spotlight & feeds**, you can mix For you picks into Spotlight or turn them off.

Under **Settings → Apps & Live TV**, you can restore hidden titles, toggle **Fill in from other apps**, and pick which apps are allowed under **Apps that fill in**.

</details>

<a id="with-vespertv"></a>
<details>
<summary><b>Using Vesper Home with VesperTV</b></summary>

<br>

[VesperTV](https://github.com/NoXqc/VesperTV) is a separate free, open-source IPTV and media player for Android TV by another developer (shared name is a coincidence). Open films and shows from Vesper Home in VesperTV, resume playback, or launch it from Live TV:

- **Open titles in VesperTV:** Hold **OK** on a movie or show and pick **Open in VesperTV** (or **Open with…**), or make it your default under **Settings → Apps & Live TV → Player app**. It opens the title page in VesperTV, or tells you if none of your playlists/add-ons have it.
- **Continue watching:** With **Continue watching access** and **Fill in from other apps** enabled, VesperTV playback progress appears on Home and resumes on **OK**. Saved-only watchlist items stay in VesperTV.
- **Live TV:** Set **Settings → Apps & Live TV → Live TV opens → Another app…** to VesperTV if you want the Live TV tile (and any remapped Live TV button) to launch it.

**Note:** Opening titles from Vesper Home requires [VesperTV 1.0.77](https://github.com/NoXqc/VesperTV/releases/tag/1.0.77) or newer.

</details>

<details>
<summary><b>Picking a player per title</b></summary>

Set your default player under **Settings → Apps & Live TV → Player app**. For a single title, hold **OK** on the play button in Details to use **Open with…** without changing your default.

Nuvio (including Arc, KE, One and Enhanced), Stremio, and [VesperTV](#with-vespertv) can open titles directly. VesperTV and compatible Nuvio/Jellyfin clients share Continue watching progress; Stremio opens titles but doesn't share Watch Next progress. You can pin Plex or Kodi to the dock as normal apps, though Vesper doesn't browse their libraries.

</details>

<details>
<summary><b>Evening mode, Ambient & sleep timer</b></summary>

- **Welcome animation:** Plays briefly on startup (skip with any button except volume/mute, or turn off under **Settings → Look & feel → Welcome animation**).
- **Evening mode & Atmosphere:** After sunset, Evening mode warms and dims the backdrop, and Vesper’s Ambient when it’s the TV’s screensaver. Under **Settings → Look & feel → Atmosphere**, you can also turn on effects like Cinema Night or Live Weather (set your city under **Settings → Home & ambient → Weather location**).
- **Ambient mode:** Set an idle delay under **Settings → Home & ambient → Ambient mode after** to fade the UI out. You can show a clock and enable **Art-Frame backdrop rotation** to cycle artwork or your own wallpapers every minute. Press **OK** over Home to open the shown title's Details page; as a screensaver over another app, **OK** just wakes the TV. In Home’s Ambient, your remote’s music buttons go to the app that’s playing and Ambient stays up. A movie or show that comes around again can show another clean backdrop (with a TMDB key).
- **Song at the top:** Under **Settings → Home & ambient → Song at the top**, show what’s playing in the clock capsule on Home and as a quiet line in Ambient: song and artist, with or without the cover, or only the cover. Off by default; needs Android’s **Notification access** ([Privacy](docs/help-and-privacy.md#privacy)), so not on Fire TV.
- **System screensaver:** Set Vesper as your TV's screensaver under **Settings → Home & ambient → TV screensaver** (Amazon's Ambient Experience overrides this on Fire TVs that have it; in-app Ambient still works over Vesper's Home).
- **Sleep timer:** At the bottom of Settings (30, 60 or 90 minutes, or **After** the current title plus 3 minutes for credits when Continue watching reports time left). For a specific clock time, hold **OK** on the gear icon on Home and pick **Sleep timer → Choose a time…**. You can extend or cancel an active timer right from Home.
- **Bedtime:** Under **Settings → Device & remote**, schedule a daily turn-off time. On Android 12 and 13 this relies on Android's **Alarms & reminders** permission (if turned off for Vesper, the TV may turn off about 10 minutes late, or later in power-saving mode). An hour beforehand, a countdown appears on Home so you can extend or cancel for the night. You can still turn the TV back on.
- **Power-off requirements:** Shield and other Android TVs need **Vesper Home button** (Android 9+) or **Network debugging**; Google TV 13+ needs **Vesper Home button** (no Network debugging); on Fire TV, Network debugging alone can't turn the TV off and power-off via the ADB-enabled service hasn't been tested yet ([What works on each TV](#what-works-on-each-tv)).

</details>

<a id="apps-and-tv-controls"></a>
## Apps & TV controls

Organize your apps, remap spare remote buttons, switch HDMI inputs, clean up storage, or enable NextDNS ad blocking on supported devices.

<details>
<summary><b>Pin, group & hide apps</b></summary>

In **All apps**, hold **OK** on any app to **Pin to Cinema Dock**. The dock holds up to ten apps. Hold **OK** on a docked icon to move it left or right.

Apps are grouped into Watch, Play, Listen and Tools. Use **Change order** to sort a group manually with the arrows. Hidden apps can be restored anytime under **Settings → Apps & Live TV → Hidden items**.

</details>

<details>
<summary><b>Quick menu, remote buttons, Shield remote & HDMI</b></summary>

Hold **OK** on the Settings gear on Home for a quick menu (**Turn off**, **Sleep timer**, **Wi-Fi**, **Sound**, **Bluetooth**, **Night dim**, **Recent apps**, and system settings). **Night dim** makes Home about a quarter darker until the morning. Holding **OK** also does something on the profile picture, **Search**, **HDMI** and **All apps** ([what each one does](docs/features.md#home)). Items your TV doesn't support are automatically hidden (for example, **Recent apps** needs **Vesper Home button** running on a device that exposes Android TV recents like the Shield, and **Sound** is hidden on Shield and Fire OS 8 where apps can't open the sound panel).

Under **Settings → Device & remote → Remote buttons**, you can assign spare remote buttons to launch an app, **All apps**, **Live TV**, Vesper settings, or disable the button completely. Core keys (Home, Back, D-pad, OK, volume, mute, power) stay untouched. Requires **Vesper Home button** enabled (see [What works on each TV](#what-works-on-each-tv) for Fire TV).

On the **NVIDIA Shield**, turning on **Vesper Home button** in Accessibility maps single-press Home to Vesper, double-press to recent apps, and long-press to All apps. The service never reads the screen. You can also remap the Shield's Netflix button (keeping Netflix installed), or turn on **Disable Netflix button** under **Settings → Device & remote → Remote buttons**, which **also disables the Netflix app** until you switch it back off.

On TVs that expose HDMI inputs to Android, an **HDMI** button appears at the top of Home (with a port picker if multiple ports are reported). Availability and actual switching depend on the TV. Hide it anytime under **Settings → Home & ambient → HDMI button**.

</details>

<details>
<summary><b>Block ads & trackers with NextDNS</b></summary>

On devices with **Network debugging**, Vesper can apply your NextDNS profile TV-wide. What gets blocked depends on your NextDNS profile.

1. Copy your profile ID from your NextDNS account. On the phone page, open **Advanced (Live TV & NextDNS)**, paste it into **NextDNS Profile ID**, and save.
2. On the TV, turn on **Settings → Device & remote → TV tweaks & storage → Ad & tracker blocking** and confirm. If the TV already uses another private DNS, Vesper names it and asks before replacing it. Use **Ad & tracker blocking** again to turn it off.

Requires Network debugging (Wireless debugging alone won't work). [Device requirements](docs/features.md#nvidia-shield-controls) · [Privacy](docs/help-and-privacy.md#privacy)

</details>

<details>
<summary><b>Storage & finding settings</b></summary>

Use **Search settings** at the top of Settings (voice or keyboard) to jump straight to any option. System settings are always at the bottom of the left column.

- Under **Settings → Device & remote → TV tweaks & storage**, check free space or open **Biggest apps**. With **Network debugging**, you can also clear app caches, adjust animation speed, and disable **Google TV recommendations** on supported TVs.
- Done with initial setup? Turn on **Hide setup checklist** at the bottom of the checklist to tuck it away under **Settings → Backup & updates → Setup checklist**.

[Device help](docs/help-and-privacy.md#troubleshooting) · [Mac & Windows tools](docs/build-and-tools.md#mac-toolkit)

</details>

<details>
<summary><b>Backup & restore</b></summary>

On the phone page, open **Backup & Restore** and tap **Download backup**. To move to another TV, scan its QR code and tap **Restore from file**.

Backups include profiles, Watchlists, Live TV favourites, and avatar photos. API keys and private links are excluded by default; if you include them, you can encrypt them with a passphrase. Custom wallpapers stay on the original TV.

[What's included in backups](docs/features.md#profiles-and-backups-optional)

</details>

<a id="updating"></a>
<details>
<summary><b>Updating & uninstalling</b></summary>

<br>

- **v1.6.0+:** With **Check for updates** enabled, Vesper checks at most once a day and shows a one-time notice on Home. Pick **Install now** (Android asks you to confirm), or update later from Settings.
- **Manual updates (v1.4.0+):** **Settings → Backup & updates → About & updates → Install now**.
- **On v1.3.3:** **Settings → Device & Live TV → About → Install now**.
- **Earlier versions:** Enter **`4975548`** in Downloader. Your settings stay intact either way.
- **Uninstalling:** On Google TV or Android TV with Google's launcher, use **Settings → Device & remote → Uninstall Vesper** first. For Fire TV and other devices, see [full update and recovery steps](docs/help-and-privacy.md#updating-and-going-back).

</details>

<br>

<p align="center">
  <img src="screenshots/v6-ambient-godfather.jpg" alt="Ambient mode showing The Godfather full screen with the time and weather in the corner" width="100%">
  <br>
  <sub><b>Ambient mode.</b> When idle, the UI fades out and leaves full-screen artwork with the clock and weather. Press <b>OK</b> over Home to open the title's details page; over another app, <b>OK</b> just wakes the TV.</sub>
</p>

<br>

---

<p align="center">
  <a href="docs/features.md">Features</a> &nbsp;·&nbsp;
  <a id="more-to-see"></a><a href="docs/features.md#more-screens">More screens</a> &nbsp;·&nbsp;
  <a href="docs/features.md#live-tv-optional">Live TV</a> &nbsp;·&nbsp;
  <a id="privacy"></a><a href="docs/help-and-privacy.md#privacy">Privacy</a> &nbsp;·&nbsp;
  <a id="troubleshooting"></a><a href="docs/help-and-privacy.md#troubleshooting">Troubleshooting</a><br>
  <a id="mac-toolkit"></a><a href="docs/build-and-tools.md#mac-toolkit">Mac &amp; Windows tools</a> &nbsp;·&nbsp;
  <a id="build-and-test"></a><a href="docs/build-and-tools.md#build-and-test">Build &amp; test</a> &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;·&nbsp;
  <a id="credits-and-licence"></a><a href="docs/help-and-privacy.md#credits-and-licence">Credits</a> &nbsp;·&nbsp;
  <a href="LICENSE">GPL-3.0 licence</a>
</p>

<p align="center">
  <sub>Vesper started as a fork of <a href="https://github.com/jyotiprakash101/horizon-home-kit">Horizon Home Kit</a>, and parts of it (like its themes) are based on <a href="https://github.com/trbrnt/Veil">Veil</a>. This product uses the <a href="https://www.themoviedb.org">TMDB</a> API but is not endorsed or certified by TMDB. Vesper hosts no video: films and shows open in your player app, and Live TV plays from the guide or your own sources.</sub>
</p>
