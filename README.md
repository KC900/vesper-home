<div align="center">

<img src="screenshots/v6-spotlight.webp" alt="Vesper Home on a TV: the spotlight drifts slowly across Blade Runner, then fades into Whalefall" width="100%">

<br>

# Vesper Home

A calm, cinematic home screen for Android TV.<br>
Full-screen film art, a small dock for your own apps, and nothing sponsored.

<br>

[**Download**](https://github.com/KC900/vesper-home/releases/latest) &nbsp;·&nbsp; Downloader code **4975548** &nbsp;·&nbsp; Android TV 8+ &nbsp;·&nbsp; [MIT licence](LICENSE)

[The one-minute film (MP4, 15 MB)](https://raw.githubusercontent.com/KC900/vesper-home/main/screenshots/vesper-1.6.0.mp4) &nbsp;·&nbsp; [What's new in 1.6.0](CHANGELOG.md#v160) &nbsp;·&nbsp; [Install](#install) &nbsp;·&nbsp; [Privacy](#privacy)

</div>

<br>

No Vesper account, no ads, no tracking. Vesper takes its artwork and details from [TMDB](https://www.themoviedb.org) and pairs nicely with [Nuvio](https://nuvio.tv), though it works fine without it. You can install it straight on the TV. On some Google TVs, switching on the Home button needs a computer.

<br>

<p align="center">
  <img src="screenshots/v6-welcome.jpg" alt="The welcome: a night sky with Vesper's evening star and small constellations" width="100%">
  <br>
  <b>A welcome when the TV turns on</b><br>
  <sub>A night sky with Vesper's evening star, for about five seconds, and then Home. Any button but volume skips it.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-browse.jpg" alt="The Watchlist shelf with Dune: Part Two in focus, its backdrop filling the screen" width="100%">
  <br>
  <b>Browse, and the whole screen follows</b><br>
  <sub>Press Down for your shelves and streaming services. Pause on a film and its artwork fills the screen.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-details.jpg" alt="Details for Dune: Part Two, with its cast, More from Dune and More like this" width="100%">
  <br>
  <b>Details, with more from the collection</b><br>
  <sub>Cast, rating and trailer. When there's a date worth knowing, it sits just under the title.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-for-you.jpg" alt="For you, with Avatar: Fire and Ash picked because you liked Avatar: The Way of Water" width="100%">
  <br>
  <b>For you</b><br>
  <sub>Picks from what you save and watch, put together on the TV itself.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-ambient.jpg" alt="Ambient mode: full-screen art with the time and the weather" width="100%">
  <br>
  <b>Walk away, and Home turns into ambient art</b><br>
  <sub>With Ambient mode on, the controls fade after a few quiet minutes. The picture stays, with the time and the weather.</sub>
</p>

<br>

## What you get

**Home**
- **Spotlight:** trending, new and popular films and series full screen, with official title logos and "Because you watched…" picks. Set a content region (*Auto* uses the country your TV is in) and it also shows local releases and titles made in your country. **New at home** marks films that came out to stream or buy in your region in the last 45 days.
- **Cinema Dock:** up to 8 of your apps, a Live TV tile (you can hide it) and All apps. Long-press an app to move, remove or hide it.
- **Shelves** (press Down from the dock):
  - **Continue watching** from Nuvio, Jellyfin apps (Wholphin, Moonfin, Zerk Play) and other Watch Next apps. It resumes in the app each card came from and shows the time left, or how much you've watched when that's all the app shares. Long-press a card to hide it.
  - **Watchlist / For you:** your saved titles, or on-device recommendations built from what you save and watch. Add up to 3 film or series lists from your **Stremio-compatible add-ons** as more sides of this shelf, with up to 30 titles each. Pick them under **Settings → Apps & sources → Lists on the Watchlist shelf** or **Spotlight & For you → Lists from add-ons**.
  - **22 streaming services**, with rows such as Top 10, popular, new and top rated (they vary by service and region).
- **Details and people:** logo, rating, synopsis, trailers, More like this, **Open with…** (Nuvio forks or Stremio), and cast and director pages with their full filmography. A film in a collection starts More like this with **More from \<collection\>**, in order, and one short date note says when a title is (or was) out at home or in cinemas in your region, or when the next episode airs.
- **Search** by voice (the Shield remote's mic) or keyboard, across films, series, people and your apps.

**Look and feel**
- **8 glass themes** (Ember, Veil, Aurora, Haze, Glacier, Bloom, Mono, Gilded), optionally tinted by the artwork.
- **Atmosphere** effects (snow, rain, leaves, embers) that can follow your weather; **Evening mode** after sunset; an **Ambient** screensaver; a **Sleep timer**.
- **Your own wallpapers** as the backdrop instead of film art: upload up to 20 from your phone, and each profile picks **Settings → Look & theme → Backdrop**.
- **Icon packs:** a compatible Android icon pack app (ADW / Nova format) re-skins your apps on Home; icons you upload from your phone still come first.
- **A welcome when the TV turns on:** a short starry sky with Vesper's evening star after the TV starts, fading into Home by itself after about five seconds; any button except volume skips it (turn it off in **Settings → Layout & weather → Welcome animation**).
- **Calm focus:** on the shelves one ring glides from card to card, and Up or Down lands on the card below or above the one you're on. **Settings → Look & theme → Reduced motion** (per profile) makes focus and pictures change in place: no gliding, card zoom, sliding shelves, smooth scrolling or drifting backdrop.
- **Readable over bright art:** a soft extra shade fades in only where the backdrop is bright behind the title or the clock.
- **Light on low-memory TVs:** on Fire TV Sticks and other low-memory TVs, Home lets go of its pictures while you watch something. Pictures on screen load first, and backdrops have their own share of the picture memory.
- **Two-panel Settings** on the TV: categories on the left, their settings on the right. What follows your profile comes first (**Look & theme**, **Spotlight & For you**), then what the whole TV shares (**Profiles**, **Layout & weather**, **Apps & sources**, **Live TV**, **Device & storage**, **Backup & updates**). Settings remembers the last page; once setup is ready, its first page is **Layout & weather**. **Search settings** at the top (or the remote's Search key) finds a setting as you type or say it and takes you right to it.

**Profiles** (optional)
- **Who's watching?** Add the people in your home under **Settings → Profiles**. Each gets their own Watchlist, For you, Continue watching, Live TV favourites, theme, atmosphere, content language and spotlight settings: in Settings they sit under **For \<name\>**. Everything under **This TV** (TMDB key, region, weather, player app, playlist, apps) stays shared. Switch with the avatar next to Search, or let Vesper ask when the TV wakes up.
- **Avatars:** a colour and initial, one of 24 built-in avatars, or a photo from your phone (kept on the TV).
- **Continue watching per person:** a new title belongs to whoever was watching, and a title two people open shows on both rows. What you watched before adding profiles stays on everyone's row until you sort it. Hold OK on a card for **Not mine**, **It's \<name\>'s** or **Show for everyone**.
- **Backup & Restore:** save all settings, profiles, watchlists and avatar photos to your phone as one file, and restore them on this TV or a new one, through **Settings → Backup & updates → Phone setup & backup (QR)**. Your TMDB key, NextDNS key, private playlist links and add-on links stay out of the file unless you tick them in; then an optional passphrase locks them inside the file (AES-256, and the phone page asks for it when you restore). Wallpapers aren't in the file.

**Shield fixes**
- **A Home button that behaves:** it always opens Vesper, and keeps double-press for recent apps and hold for All apps (most custom launchers lose both). It uses an accessibility service that never reads the screen.
- **Netflix button kill switch:** disables Netflix (your login stays) so the remote's Netflix button stops opening it or its Play Store page. Switch it off to bring Netflix back.
- **Storage page:** free space, a cache cleaner that keeps you signed in, and your biggest apps.
- **TV tweaks:** NextDNS ad blocking, faster animations, Google TV recommendations off, and a way back to the stock launcher.

**Live TV** (optional): a TV guide with live previews, from free public channels, **your own playlist** or **TV add-ons**. See [Live TV](#live-tv-optional).

## More to see

<table>
  <tr>
    <td width="50%"><img src="screenshots/v5-profiles.png" alt="Who's watching?"><br><sub><b>Who's watching?</b> A profile for everyone, switched from the avatar next to Search.</sub></td>
    <td width="50%"><img src="screenshots/v5-avatars.png" alt="Avatar chooser"><br><sub><b>Avatars.</b> 24 built in, or a photo from your phone.</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="screenshots/v4-service.png" alt="A streaming service page"><br><sub><b>Streaming services.</b> New releases, popular picks and, where there is one, a Top 10.</sub></td>
    <td width="50%"><img src="screenshots/v4-person.png" alt="A person page"><br><sub><b>Cast and directors.</b> A short bio and everything they made.</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="screenshots/v6-settings.jpg" alt="Settings, with Search settings at the top"><br><sub><b>Settings.</b> Categories on the left, their settings on the right, and a search at the top.</sub></td>
    <td width="50%"><img src="screenshots/v4-search.png" alt="Search"><br><sub><b>Search.</b> By voice or keyboard, across films, series, people and your apps.</sub></td>
  </tr>
  <tr>
    <td width="50%"><img src="screenshots/v4-all-apps.png" alt="All apps"><br><sub><b>All apps.</b> Grouped, with hide, pin and dock order.</sub></td>
    <td width="50%"><img src="screenshots/v5-livetv.png" alt="TV guide"><br><sub><b>Live TV</b> (optional). A guide with a live preview.</sub></td>
  </tr>
</table>

## Install

You need an **Android TV 8+ or Google TV** device and a free **[TMDB API key](https://www.themoviedb.org/settings/api)**. For Continue watching and playback, add **[Nuvio](https://nuvio.tv)** or a fork (Nuvio Arc, KE, One, Enhanced). **Stremio** works as the player too, but it keeps its Continue Watching to itself, so its titles don't show on Vesper's row.

### On the TV (recommended)

1. Open **Downloader by AFTVnews**, enter code **`4975548`** and install. *(Or download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest).)*
2. Open **Vesper Home** and choose **Open setup checklist**. It has four steps:
   - **TMDB API key:** scan the QR code with your phone (same Wi-Fi) and paste the key. The same phone page uploads custom app icons.
   - **Default home app:** Android's own chooser, so the TV starts in Vesper. No ADB needed.
   - **Home button:** switch on **Vesper Home button** in Accessibility. *(On Android 13+ Google TV, if Android keeps it off as a "restricted setting", run the `use-vesper-home` script from a computer. Google TV 13+ has no Network debugging, so **Settings → Device & storage → Home screen** only does it there after `adb tcpip 5555` from a computer.)*
   - **Continue watching access:** lets Vesper read Continue watching from Nuvio, Jellyfin apps and other TV apps that share it with Android (Stremio doesn't, as of version 1.14).

That's it. To remove Vesper cleanly, use **Settings → Device & storage → Uninstall Vesper**: it restores Google's home screen first.

### Updating

- **From Vesper (1.3.3 and later):** with **Check for updates** on (it is unless you turned it off), Vesper looks for a new version once a day. When one is out, a small dot appears on the Settings icon (from 1.6.0 Home also says so once, with **Install now** and **Later**). Go to **Settings → Backup & updates → About & updates** and choose **Install now**. Vesper downloads the update, checks it, and hands it to Android. Android asks you to confirm the install. The first time, it also asks you to allow **Install unknown apps** for Vesper Home.
- **With Downloader:** enter code **`4975548`** again and install. This always works, and it's how you get to 1.3.3 from an older version.

Either way, your settings stay.

> [!NOTE]
> A few device tweaks (Disable Netflix button, NextDNS, faster animations, clear all caches) need **Network debugging**. Shield TV and most Android TV boxes have it; Google TV devices with only Wireless debugging don't.

<details>
<summary><b>From a Mac</b> (ADB toolkit)</summary>

<br>

Turn on **Network debugging** on the Shield first: *Settings → Device Preferences → About*, click *Build* 7 times, then *Developer options → Network debugging*.

1. Install ADB (no JDK or Android SDK needed):
   ```bash
   brew install --cask android-platform-tools
   ```
2. Download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest) into `windows/` (or the repo folder).
3. Save your TV's address and keys in `~/.config/vesper-kit/config.env`, outside the repo:
   ```bash
   mkdir -p ~/.config/vesper-kit
   cat <<'EOF' > ~/.config/vesper-kit/config.env
   IP=192.168.1.50:5555
   TMDB_KEY=your_tmdb_api_key
   # Optional:
   # LIVETV=https://your-livetv-worker.workers.dev
   # NEXTDNS_ID=your_profile_id
   # NEXTDNS_KEY=your_nextdns_api_key
   EOF
   ```
   Already have `windows/config.bat`? `mac/migrate-config-local.command` copies it over.
4. Run `mac/install-vesper.command`. It backs up your current Home and accessibility settings, installs the APK, sends your keys over local ADB, sets Vesper as Home and adds its Home-button service (other accessibility services stay on).

To build from source instead, run `mac/build-and-install.command` (see [Build and test](#build-and-test)).

</details>

<details>
<summary><b>From Windows</b></summary>

<br>

These scripts come from the original kit. I haven't tested them since the rename, so please open an issue if one misbehaves.

1. Download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest) into `windows/`.
2. Run `windows/get-adb.bat`, then `windows/find-projector.bat` (or `windows/pair-device.bat` for Wireless debugging on Android 11+).
3. Run `windows/setup-config.bat` to save your TV's address and keys in `windows/config.bat` (not committed).
4. Run `windows/install-vesper.bat`.

</details>

The install scripts send your keys straight from your computer to your TV over local ADB, and Vesper only uses each key with its own service (TMDB, NextDNS or your Live TV worker). Want help along the way? [`SETUP-WITH-CLAUDE.md`](SETUP-WITH-CLAUDE.md) walks through setup with Claude.

## Live TV (optional)

- **Free channels:** [`livetv-addon/`](livetv-addon/README.md) is a small Cloudflare Worker you host yourself. It brings public channels from community-maintained sources, with guides: a full TV guide, an overlay guide while watching, and a live preview behind the Home tile.
- **Your own playlist:** have an IPTV subscription or your own M3U list? Add its link under **Settings → Backup & updates → Phone setup & backup (QR) → Advanced → My playlist**, with an optional XMLTV guide link. Its channels appear in the TV guide as **📺 My playlist**, with your groups as categories, favourites, zapping and the Home tile's "On now" preview.

<details>
<summary><b>How My playlist works</b></summary>

<br>

- **Links:** M3U / M3U8. Leave the guide link blank to use the `url-tvg` / `x-tvg-url` guide named inside the playlist. A server on your own network (Threadfin, xTeVe, Tvheadend, `192.168.x.x:port/…`) can be typed without `http://`. A new playlist link replaces the old one and the guide link that went with it.
- **Live channels only:** films and series (`/movie/` and `/series/` links, `.mkv` / `.avi` files) are left out. Up to 20,000 channels. Several links for one channel become **Try another link**.
- **Headers:** `#EXTVLCOPT:http-user-agent` / `http-referrer` (or the same names as `#EXTINF` attributes) and Kodi-style `link|User-Agent=…&Referer=…` are passed on to the stream.
- **Guide:** plain or gzipped XMLTV, even hundreds of MB, is read as a stream once a day. Only your channels' next ~30 hours are kept.
  - Channels match on `tvg-id`, else on their name; a guide's `One.be` also fills `One.be@HD` and `One.be@SD`. Channels without a match say "No TV guide".
  - A guide that breaks off is tried again a few hours later (if it breaks off again, the next day).
- **Reloads:** the list and guide reload daily, 30 minutes after a failed download, or right away with **Settings → Live TV → My playlist → Reload now**. If a reload fails (an expired subscription, say), that row says why and the saved channels keep working.
- **Playback:** Android's built-in player, like the free channels.
  - HLS (`.m3u8`) works best, and Vesper picks its sharpest variant. Other links (`.ts`, Xtream `/live/…`) go straight to the player with no extra connection first.
  - The guide and the Home tile play a muted preview of the focused channel, which uses a connection. On a one-connection subscription, close other players first.
  - If a provider's `.ts` links don't play, ask it for the HLS / m3u8 version of your link.
- **Privacy:** playlist links usually contain your login.
  - The link stays on the TV in Vesper's private storage and is never logged. Android's backup is off for Vesper, but a full device-to-device transfer may still copy app data.
  - After saving, Settings and the phone page only show the channel count.
  - **Settings → Live TV → My playlist → Remove from this TV** deletes it.
- Vesper doesn't ship, recommend or configure any lists or providers.

</details>

- **Stremio-compatible TV add-ons:** paste an add-on's link (it ends in `manifest.json`) under **Phone setup (QR) → Add-ons**. No Stremio app is needed. Each channel list appears under **My add-ons** in the guide, as **📡 \<name\>**.

<details>
<summary><b>How Stremio-compatible add-ons work</b></summary>

<br>

- **Pick lists from either page:** choose **Settings → Apps & sources → Lists on the Watchlist shelf**, or **Spotlight & For you → Lists from add-ons**. An add-on’s own menu also offers **Pick its lists for the Watchlist shelf** when it has film or series lists.
- **One list for both uses:** up to 6 add-ons, shared by the whole TV. Channel lists (catalogs of type `tv`) go to Live TV; film and series lists can be picked per profile for the Watchlist shelf, with up to 30 cards per list. The Stremio and Nuvio add-on links work here without either app installed. An add-on that has neither (a stream-only add-on) isn't saved.
- **Channels:** read page by page (up to 3,000 per list) and saved on the TV, with the add-on's groups as categories. A list that only answers per group is read group by group. A reload that fails or comes back with fewer channels keeps the ones saved last time.
- **Guide:** from the add-on's `meta` for each channel (its `videos` with start and end times), loaded for the channel in focus and the next few.
- **Playback:** the add-on's `stream` links are fetched when you tune in and reused for 10 minutes (an add-on's links often expire). `http(s)` links only, with the add-on's request headers.
- **Links that need setting up:** an add-on whose manifest says it must be configured first is refused; set it up on its own page and paste the link its **Install** or **Copy link** button gives.
- **Reloads:** each add-on's manifest is read again once a day; **Settings → Apps & sources → Add-ons** reloads or removes one right away.
- **Health:** the same page says how many add-ons had a problem, and an add-on's menu when it last worked or what went wrong (and whether saved lists stood in). It comes from requests Vesper makes anyway: nothing is checked in the background.
- **Privacy:** add-on links can hold an API key or password. They stay in Vesper's private storage, are never logged, aren't shown again after saving (Settings and the phone page only show the add-on's name), and stay out of backups unless you include secrets. A title you save from an add-on list is looked up on TMDB first; pictures from the add-on's own servers (rating posters, say, whose links can hold your key) aren't saved with it, as your Watchlist is part of every backup.

</details>

## Privacy

No accounts, no analytics, no crash reports. These are the network requests Vesper makes, or triggers through Android:

| Service | When | What for |
|---|---|---|
| **TMDB** (your own key) | Always | Artwork, logos, details, search and service rows. Your Continue watching titles are looked up too, for their artwork, kids' sorting and "Because you watched…" picks. |
| Fallback catalog (`7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club`) | Only without a TMDB key, or when TMDB returns no rows | Streaming service rows |
| **Open-Meteo**; **ipapi.co**, **geojs.io**, **ipwho.is** | While Weather is on. The IP lookups are skipped when you set a city (**Settings → Layout & weather → Weather location**). | Forecast and location |
| Android speech recognition | When you use voice search | Your TV's speech provider (Google on Shield) may send the audio to its servers |
| GitHub and Wikimedia | Showing service tiles | Service logos and covers |
| Your YouTube app (YouTube, SmartTube, TizenTube Cobalt…) | When you open a trailer | The trailer |
| GitHub Releases API | At most once a day while **Check for updates** is on (toggleable in **Settings → Backup & updates**), or when you tap **About & updates** | Checking for a newer version (and downloading the verified APK when you tap **Install now**) |
| Your Live TV worker (and its channel data on GitHub), NextDNS | Only if you set them up | Free channels and guides; DNS ad blocking |
| Your playlist and guide links | Only if you add a playlist: daily, 30 minutes after a failed download, and on **Reload now**; streams and logos when you watch or preview | Your channels |
| Your add-ons | Only if you add one: its manifest daily, picked lists every 3 hours, channel lists when you open them in the guide, guides for the channels in focus, streams when you watch | Channels, guides and lists |

- **Continue watching** comes from Android's TV provider on the TV itself (where Nuvio and the other apps write it).
- **Phone setup** runs a small web server on your local network only while its QR code is open. A fresh random token protects it, and it closes when you press Done. Your phone only talks to the TV; the TV then checks what you enter where it needs to: a TMDB key with TMDB, a weather city with Open-Meteo, and a new add-on with that add-on. A backup goes straight from the TV to your phone, and a restore straight back.

## Troubleshooting

- **ADB says "unauthorized":** accept *Allow debugging* on the TV and tick *Always allow*.
- **Wireless debugging (Android 11+):** pair once with `adb pair <ip>:<pair-port>` or `windows/pair-device.bat`. The port can change after a reboot.
- **The phone setup page won't load:**
  - Put the phone on the **same Wi-Fi** as the TV (not a guest network) and turn off mobile data and any VPN.
  - With Chrome on iPhone, allow **Local Network** in *Settings → Privacy & Security*, or use Safari.
  - Or press **Type TMDB key on TV** in the QR dialog.
- **No weather:** set your city in **Settings → Layout & weather → Weather location**. Some providers and ad blockers block IP location.
- **Continue watching is empty:** check that **Continue watching access** is done in **Settings → Setup checklist**: it lets Vesper read Nuvio, Jellyfin apps and other TV apps that share their Continue watching with Android (Stremio doesn't). With Nuvio Arc, the row follows the active profile; switch profiles in Nuvio and Home catches up in a few seconds.
- **A plain screen says "Vesper Home kept stopping":** Home stopped three times within five minutes, so Vesper shows your apps by name with **Android settings**, **Vesper settings** and **Try Vesper again** instead. *Try Vesper again* is one try. If it comes back, look for an update in **Vesper settings → About & updates** (another version of Vesper brings Home back by itself), or change what you changed last in Vesper settings. The last line on that screen says where Home stopped; add it to a bug report. Nothing is sent anywhere.
- **The Home button opens Google TV again:** force-stopping Vesper turns its Home-button service off. Turn **Vesper Home button** back on in **Settings → Device & storage → Home button (Accessibility)**, or run `mac/use-vesper-home.command` / `windows/use-vesper-home.bat`.
- **The Home button never switches to Vesper:**
  - **Google TV (Android 13+):** if **Vesper Home button** is greyed out as a *restricted setting*, or turns straight back off, and Vesper's App info has no option to allow it, run `mac/use-vesper-home.command` / `windows/use-vesper-home.bat` from a computer. Google TV 13+ has no Network debugging, so **Settings → Device & storage → Home screen** only works there after `adb tcpip 5555` from a computer (until the TV restarts). Both allow the restricted setting first.
  - **Fire TV:** Fire OS has no default home app setting, and Amazon blocks apps from taking over the Home button, so Home always opens Amazon's home screen. Vesper still works as an app: open it from **Your Apps & Channels** and move it to the front of the row.

## Mac toolkit

Double-click any of these in `mac/`. Scripts that change device settings back up the old values to `windows/backup/` first, and every tweak has an undo script. If your router gives the TV a new address, the scripts find it over mDNS and tell you.

| Script | What it does | Undo |
|---|---|---|
| `install-vesper` | Back up Home and accessibility settings, install a release APK, set up Vesper | `use-original-home`, `uninstall-vesper` |
| `build-and-install` | Build from source, then run `install-vesper` | `use-original-home`, `uninstall-vesper` |
| `vesper-rollback` | Roll back to an earlier Vesper commit, keeping your settings | run again with a newer ref |
| `use-vesper-home` / `use-original-home` | Switch Home and the Home button between Vesper and stock Google TV | each other |
| `restart-vesper` | Restart Vesper and return to Home | |
| `health-check` | Read-only check of Home, the Home-button service, Nuvio, DNS, storage and keys | |
| `weekly-check-on` | Run `health-check` every Sunday; notify only if something's off | `weekly-check-off` |
| `ad-block-on` | Encrypted NextDNS across the TV | `ad-block-off` |
| `apps-off` | Disable the apps in `unused-apps.txt` (their data stays) | `apps-on` |
| `netflix-off` | Disable Netflix so the remote button stays quiet | `netflix-on` |
| `speed-up` | 0.5× animations, Google TV recommendations off | `undo-speed-up` |
| `free-up-space` | Clear every app's cache (sign-ins and settings stay) | |
| `picture-sound-check` | Read-only report of display and audio output | |
| `screenshot-tv` | Save a TV screenshot to your Desktop | |
| `type-on-tv` | Type text from your Mac into the focused field on the TV | |
| `reboot-shield` | Restart the Shield | |

`windows/` has matching `.bat` scripts: `install-vesper`, `update-vesper`, `use-vesper-home`, `use-original-home`, `uninstall-vesper`, `ad-block-on/off`, `speed-up/undo-speed-up`, plus XGIMI power scripts.

## Build and test

There is no Gradle. `launcher/build.sh` compiles with JDK 17 and the Android SDK (`build-tools;34.0.0` and `platforms;android-30`) in a few seconds:

```bash
launcher/build.sh   # → launcher/build/VesperHome.apk
```

The regression checks also run on GitHub Actions for every push and pull request:

```bash
SDK_JAR="$ANDROID_HOME/platforms/android-30/android.jar"
mkdir -p launcher/build/test-classes
javac -cp "launcher/build/classes:$SDK_JAR" -d launcher/build/test-classes launcher/tests/RefreshRegression.java
java -cp "launcher/build/test-classes:launcher/build/classes:$SDK_JAR" com.vesper.home.RefreshRegression
```

**Signing**
- Local builds and forks are signed with `launcher/local.keystore`, created automatically and not committed. If you installed a release APK, uninstall it once before installing your own build.
- Official releases are signed with a private release key kept outside the repo (`launcher/make-release-key.sh` → `~/.config/vesper-kit/signing/`). CI gets it from the `VESPER_RELEASE_KEYSTORE` and `VESPER_RELEASE_PASS` secrets.
- Coming from **Horizon Home**? Vesper is `com.vesper.home`, so it installs next to Horizon with fresh settings. Uninstall Horizon afterwards so the two don't fight over the Home button.

## Credits and licence

Vesper started as a fork of [Horizon Home Kit](https://github.com/jyotiprakash101/horizon-home-kit) by jyotiprakash101 (MIT), which was built around an XGIMI projector. After reworking nearly all of Home, Settings, search and details, and adding the Shield fixes and the Mac toolkit, it became its own thing. The optional Live TV guide and the Windows scripts still come from the original kit. I build and test on a Shield TV Pro from a Mac.

- Visual inspiration: [Veil](https://github.com/trbrnt/Veil) by trbrnt (a separate codebase with the same calm dark-glass feel).
- Film and series data and artwork: [TMDB](https://www.themoviedb.org). *This product uses the TMDB API but is not endorsed or certified by TMDB.*
- Weather and location: [Open-Meteo](https://open-meteo.com), [ipapi.co](https://ipapi.co), [GeoJS](https://www.geojs.io) and [ipwho.is](https://ipwho.is).
- Watching: [Nuvio](https://nuvio.tv) and Nuvio Arc.
- Live TV listings and guides: [iptv-org](https://github.com/iptv-org), [Free-TV/IPTV](https://github.com/Free-TV/IPTV), [AdeelWajid/iptv_validated_list](https://github.com/AdeelWajid/iptv_validated_list), [i.mjh.nz](https://github.com/matthuisman/i.mjh.nz), [epg.pw](https://epg.pw) and epgshare01.
- Font: Manrope (SIL Open Font License 1.1).

MIT licence: see [`LICENSE`](LICENSE). Not affiliated with NVIDIA, Google, XGIMI, TMDB, Nuvio or any streaming service. Vesper hosts no video: it shows metadata from keys you provide and opens apps already on your TV.
