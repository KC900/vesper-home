# Vesper Home Kit

An ad-free, movie-first home screen for Android TV, built and tested on my **NVIDIA Shield TV Pro**. Full-screen artwork, frosted glass controls, a small dock for your own apps, and zero sponsored rows. Uses [TMDB](https://www.themoviedb.org) for artwork/metadata and pairs nicely with [Nuvio](https://nuvio.tv) (works fine without it too).

The launcher itself (`launcher/`) is ~360 KB of plain Java and Android SDK with no Gradle. The repo also includes Mac and Windows scripts for installing over ADB and cleaning up the Shield — or you can install straight on the TV with no computer using the built-in Phone QR setup.

**v1.3.1** · [Changelog](CHANGELOG.md) · Downloader code: **`4975548`** · MIT licence · no account, no telemetry

![Vesper Home](screenshots/v4-home.png)

▶️ **[Watch the 39-second highlight reel](screenshots/vesper-reddit.mp4)** · **[Full 2:24 walkthrough](screenshots/vesper-demo.mp4)** (captured straight off a Shield TV Pro) — spotlight, details sheet, director filmography, shelves, streaming service pages, search, themes, atmosphere effects, and Shield tweaks.

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="screenshots/v4-shelves.png" alt="Shelves"><br><b>Shelves</b> — Continue watching (with time left and "done by"), Watchlist, and streaming services</td>
    <td width="50%"><img src="screenshots/v4-service.png" alt="Service page"><br><b>Streaming service pages</b> — Top 10, popular, new, and top-rated rows for 21 services</td>
  </tr>
  <tr>
    <td width="50%"><img src="screenshots/v4-details.png" alt="Details"><br><b>Details sheet</b> — official logo, TMDB rating, director, cast, trailers, and More like this</td>
    <td width="50%"><img src="screenshots/v4-person.png" alt="Person page"><br><b>Cast &amp; director pages</b> — bio and filterable filmography without leaving Home</td>
  </tr>
  <tr>
    <td width="50%"><img src="screenshots/v4-settings.png" alt="Settings"><br><b>Settings</b> — paged glass drawer right over the backdrop</td>
    <td width="50%"><img src="screenshots/v4-search.png" alt="Search"><br><b>Search</b> — voice (Shield remote mic) or keyboard across movies, shows, people, and apps</td>
  </tr>
  <tr>
    <td width="50%"><img src="screenshots/v4-all-apps.png" alt="All apps"><br><b>All apps</b> — auto-grouped, with hide, pin, and dock reordering</td>
    <td width="50%"><img src="screenshots/06-tv-guide.png" alt="TV guide"><br><b>Live TV guide</b> (optional) — live preview with country, category, and language filters</td>
  </tr>
</table>

## Background

This started as a fork of [Horizon Home Kit](https://github.com/jyotiprakash101/horizon-home-kit) (originally built around an XGIMI projector). After reworking pretty much the whole home screen, settings, search, details/person browsing, and adding Shield-specific fixes and a Mac toolkit, it turned into its own thing, so I renamed it **Vesper Home**.

Everything from the original kit that's still useful (the optional Live TV guide and Windows scripts) is still in here, though I've only really tested things on my Shield TV Pro from a Mac.

## What's in it

### Home & browsing
- **Full-screen spotlight** with official TMDB title logos, cycling through trending, new, popular, and "Because you watched…" picks. Left/Right on **More info** steps through titles; auto-rotation pauses whenever you're in the dock so art doesn't shift under you.
- **Floating Cinema Dock** for up to 6 apps, plus a Live TV tile (which plays a muted live channel if you set up the Live TV addon) and All apps. Long-press any app to move it left/right, remove it, hide it, reset a custom icon, or open App info. Removing an app leaves it gone instead of pulling in random stand-ins.
- **Sliding shelves** (press Down from the dock): **Continue watching** synced live from Nuvio, Jellyfin clients (Wholphin, Moonfin, Zerk Play), and other Watch Next apps (resumes in the app each card came from, with time left, "done by", kids' titles tucked at the end, and long-press to **Hide from Continue watching**), your **Watchlist / For you** shelf (switch between saved titles and on-device TMDB recommendations via the leading switch tile, with long-press **Not interested**), and **21 streaming service pages** (Netflix, Apple TV+, Prime Video, Disney+, HBO Max, Hulu, Criterion, MUBI, Crunchyroll, and more).
- **Details & person pages**: click any title for its logo, rating, runtime, expandable synopsis, YouTube trailers, **More like this**, **"Open with…"** (Nuvio forks + **Stremio**), and clickable cast + director pages with full filterable filmographies (`All / Movies / Series / Directing`). Back always takes you right back where you were.
- **Voice & keyboard search** across films, series, actors, directors, and installed apps. Voice listens directly inside the search sheet so it works properly on Android TV 11 (where the system voice popup doesn't hand results back cleanly).

### Look & feel
- **Liquid glass UI** with **8 themes** (Ember, Veil, Aurora, Haze, Glacier, Bloom, Mono, Gilded) and optional artwork-matched accents.
- **Atmosphere** (optional): subtle snow, rain, autumn leaves, cosy embers, or cinema-night effects that can follow your local weather or a fixed mood.
- **Evening mode** (dims and warms artwork after sunset), **Ambient mode** (idle screensaver with rotating cinema stills, off by default), and a **Sleep timer** with a live countdown chip (`+15m / +30m / Cancel`).
- **Paged Settings drawer** right on the TV — poster labels, edge margin, 12/24h clock, °C/°F weather + manual city picker, classic vs dock layout, spotlight filters + **New titles every** batch timer (1 h – Daily), **Content language & region** (with automatic English/US fallbacks), **Player app** (Nuvio forks + Stremio), custom app icons (via phone QR upload), and device tweaks.

### Shield fixes
- **Home button that actually behaves:** an accessibility service catches Home so it always opens Vesper (it never reads screen content), while keeping **double-press for recent apps** and **hold for All apps** — both of which most custom launchers lose.
- **Kill switch for the Netflix button:** in **Settings → Device & Live TV → Disable Netflix button**. Since NVIDIA intercepts the button before apps see it, this disables Netflix (keeping your login/data) and bounces you straight back whenever the Shield tries to open its Play Store page. Flip it off to bring Netflix back.
- **Storage page** (**Settings → Storage**): free space, one-click cache cleaner for all apps (you stay signed in everywhere), and your biggest apps with quick links to App info — handy on the 16 GB Shield.
- **Other TV tweaks** right in Settings: NextDNS ad blocking, 0.5× animations, Google TV recommendations on/off, and switching back to the stock launcher any time.

### Live TV (optional)
`livetv-addon/` is a small Cloudflare Worker you host yourself for free. It pulls ~15,500 public channels with guides so Vesper gets a TiviMate-style EPG, an overlay guide while watching, and live previews behind the Home tile. See [`livetv-addon/README.md`](livetv-addon/README.md).

**Bring your own playlist.** Have an IPTV subscription or your own M3U/M3U8 list? Add its link under **Settings → Phone setup (QR) → Advanced → My playlist**, with an optional **Guide (XMLTV) link** (leave it blank to use the `url-tvg` / `x-tvg-url` guide named inside the playlist). A server on your own network (Threadfin, xTeVe, Tvheadend, `192.168.x.x:port/…`) can be typed without `http://`. A new playlist link replaces the old one and the guide link that went with it. Its channels show up in the TV guide as **📺 My playlist** at the top of the country list, next to the free sources, with your playlist's groups as categories, favourites, channel zapping, the overlay guide and the Home tile's "On now" preview.
- **Live channels only:** films and series in provider lists (`/movie/` and `/series/` links, `.mkv`/`.avi` files) are left out; up to 20,000 channels. Several links for the same channel become **Try another link**.
- **Headers:** `#EXTVLCOPT:http-user-agent` / `http-referrer` (or the same names as `#EXTINF` attributes) and Kodi-style `link|User-Agent=…&Referer=…` are passed on to the stream.
- **Guide:** plain or gzipped XMLTV, even hundreds of MB, is read as a stream once a day and only your channels' programmes for the next ~30 hours are kept. Channels match on `tvg-id` (a guide's `One.be` also fills `One.be@HD` and `One.be@SD`), else on their name; channels without a match say "No TV guide". A guide that breaks off is kept and tried again a few hours later (if it breaks off again, the next day).
- **Reload and errors:** the list and guide are reloaded daily (a failed download is retried after 30 minutes), or right away with **Settings → Device & Live TV → My playlist → Reload now**. If a reload fails (an expired subscription, say), that row says why and the saved channels keep working.
- **Playback** uses Android's built-in player, like the free channels: HLS (`.m3u8`) works best, and Vesper picks its sharpest variant. Other links (`.ts`, Xtream `/live/…`) go straight to the player without an extra connection first. Note that the guide and the Home tile start a muted preview of the focused channel, which uses a connection: on a one-connection subscription, close other players first. If a provider's `.ts` links don't play, ask it for the HLS / m3u8 version of your link.
- **Privacy:** playlist links usually contain your login, so the link stays on the TV in app-private storage (Android's backup is off for Vesper; a full device-to-device transfer may still copy app data), is never logged, and isn't shown again after saving: Settings and the phone page only show the channel count. Remove it with **Settings → Device & Live TV → My playlist → Remove from this TV**. Vesper doesn't ship, recommend or configure any lists or providers.

---

## Install

You'll need:
- An Android TV 8+ / Google TV device.
- A free [TMDB API key](https://www.themoviedb.org/settings/api) for artwork, logos, details, and search.
- *(Optional)* [Nuvio](https://nuvio.tv) (or a fork such as **Nuvio Arc**, **Nuvio KE**, **Nuvio One**, or **Nuvio Enhanced**) for Continue watching and playback.

### Directly on the TV (no computer needed)
1. Open **Downloader by AFTVnews** on your TV and enter code **`4975548`** *(or grab `VesperHome.apk` from **Releases → latest**)* and install it.
2. Open **Vesper Home** and press **OK** on **Open setup checklist** (4 quick rows in one place):
   - **TMDB API key:** scan the QR code on your phone (same Wi-Fi/LAN) and paste either TMDB's short API Key or long Read Access Token — Vesper verifies it on save. On the same phone page you can upload **custom icons** for any app, Live TV, All apps, or Settings.
   - **Default home app:** uses Android's built-in home chooser so your TV boots straight into Vesper without ADB or disabling Google's launcher.
   - **Home button (Accessibility):** shows a short guide, then opens Accessibility settings to switch on **Vesper Home button** *(on Android 13+ Google TV, you may need "Allow restricted settings" in Vesper's App info first)*.
   - **Continue watching access:** allows reading Continue watching from Nuvio, Jellyfin apps (Wholphin, Moonfin, Zerk Play), Stremio, and other Android TV apps.
3. To uninstall safely later, use **Settings → Device & Live TV → Uninstall Vesper** (restores Google's home screen and accessibility first before opening Android's uninstall screen).

*(Note: optional system tweaks inside **Settings → Device & Live TV** — like Disable Netflix button, NextDNS, 0.5× animations, and clearing all app caches — use local Network debugging, which works on Shield TV and Android TV boxes with Network debugging, but not on Wireless-debugging-only Google TV devices.)*

### Mac (ADB toolkit — what I use)
*(Needs **Network debugging** enabled on Shield: Settings → Device Preferences → About → click Build 7 times → Developer options → Network debugging.)*
1. Install ADB (no JDK or Android SDK needed):
   ```bash
   brew install --cask android-platform-tools
   ```
2. Grab `VesperHome.apk` from **Releases → latest** and drop it into `windows/` (or the repo folder).
3. Save your Shield's IP and keys locally in `~/.config/vesper-kit/config.env` (stays outside the repo):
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
   *(Already have `windows/config.bat`? `mac/migrate-config-local.command` copies it over.)*
4. Run `mac/install-vesper.command`. It backs up your current Home and accessibility settings first, installs the APK, pushes your keys over local ADB, sets Vesper as Home, and adds Vesper's Home-button service while keeping any other accessibility services intact.

*(Want to compile from source instead? See **Build, test & signing** below and run `mac/build-and-install.command`.)*

### Windows
*(Carried over from upstream — I haven't personally tested the `.bat` files since the rename, so let me know if anything acts up.)*
1. Grab `VesperHome.apk` from **Releases → latest** and drop it into `windows/`.
2. Run `windows/get-adb.bat`, then `windows/find-projector.bat` (or `windows/pair-device.bat` for Wireless debugging on Android 11+).
3. Run `windows/setup-config.bat` to save your IP and keys in `windows/config.bat` (gitignored).
4. Run `windows/install-vesper.bat`.

If you want Claude to walk through setup with you, see [`SETUP-WITH-CLAUDE.md`](SETUP-WITH-CLAUDE.md).

The install scripts send your keys straight from your computer to your TV over local ADB; Vesper only uses each key with its own configured service (TMDB, NextDNS, or your Live TV worker).

---

## Mac toolkit

Double-click any of these in `mac/`. Scripts that change device settings back up your previous values to `windows/backup/` first, and every device tweak has an undo script.

| Script | What it does | Undo |
|---|---|---|
| `install-vesper` | Back up Home/accessibility settings, install a release `VesperHome.apk`, and set up Vesper Home | `use-original-home`, `uninstall-vesper` |
| `build-and-install` | Build from source, then run `install-vesper` | `use-original-home`, `uninstall-vesper` |
| `vesper-rollback` | Rebuild and roll back to an earlier Vesper commit without losing settings | run again with a newer ref |
| `use-vesper-home` / `use-original-home` | Switch Home and the Home button between Vesper and stock Google TV | each other |
| `restart-vesper` | Restart Vesper and return to Home | |
| `health-check` | Read-only check (home screen, Home-button service, Nuvio, DNS, storage, keys) | |
| `weekly-check-on` | Run `health-check` every Sunday and notify only if something's off | `weekly-check-off` |
| `ad-block-on` | Turn on encrypted NextDNS across the Shield | `ad-block-off` |
| `apps-off` | Disable unused apps listed in `unused-apps.txt` (keeps their data) | `apps-on` |
| `netflix-off` | Disable Netflix so the remote button stays quiet (same as Settings) | `netflix-on` |
| `speed-up` | 0.5× animations + Google TV recommendations off | `undo-speed-up` |
| `free-up-space` | Clear every app's cache (keeps sign-ins and settings) | |
| `picture-sound-check` | Read-only report of Shield display/audio output | |
| `screenshot-tv` | Save a TV screenshot to your Desktop | |
| `type-on-tv` | Type text from your Mac into the focused field on the TV | |
| `reboot-shield` | Reboot the Shield | |

If your router gives the Shield a new IP, the scripts check mDNS automatically and tell you the new address.

The `windows/` folder has matching `.bat` scripts (`install-vesper`, `update-vesper`, `use-vesper-home`, `use-original-home`, `uninstall-vesper`, `ad-block-on/off`, `speed-up/undo-speed-up`, and XGIMI power scripts).

---

## Privacy

No accounts, no analytics, no crash reporting. Network requests Vesper makes (or triggers via Android):
- **TMDB** (using your own API key) for artwork, logos, details, search, service catalogs, and matching titles from your local Continue watching row (so Vesper can fetch metadata, sort kids' titles, and build "Because you watched…" picks).
- **Fallback catalog service** (`7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club`) for streaming service rows if no TMDB key is set or TMDB returns no rows.
- **Open-Meteo** (forecast & optional city search) and automatic IP location fallbacks (**ipapi.co**, **geojs.io**, **ipwho.is**). Setting a manual city in **Settings → More appearance options → Weather location** (or via Phone setup) skips all IP lookups; turning **Weather** off touches none of them.
- **Android system speech recognition** (`SpeechRecognizer`) when you use voice search — depending on your TV's speech provider (Google on Shield), voice audio may be transmitted to remote servers for transcription.
- Your own **Live TV worker** (plus the upstream channel data on GitHub if you open the Live TV guide) and **NextDNS**, only if you configure them.
- **Your own playlist and its guide** (the links you entered: once a day, again after 30 minutes when a download failed, and when you press **Reload now**), and the channels' streams and logos when you watch or preview them, only if you add a playlist.
- Public image hosts for service tiles (GitHub, Wikimedia, Tumblr, Dribbble), and YouTube/SmartTube when you open a trailer.
- **Phone setup & custom icons** runs a temporary HTTP server strictly on your local Wi-Fi/LAN while the QR dialog is open (protected by a fresh random session token, shut down immediately when you press Done, never touches external servers).
- **GitHub Releases API** (`api.github.com/repos/KC900/vesper-home/releases/tags/latest`) at most once per day when you open Settings (or when you click **About**) to check if a newer release is out.

Continue watching originates locally from Android's TV provider (where Nuvio writes it), and those watched titles are queried against TMDB for matching metadata and artwork.

---

## Build, test & signing

No Gradle — `launcher/build.sh` compiles with JDK 17 and the Android SDK (`build-tools;34.0.0` + `platforms;android-30`) in a few seconds:

```bash
launcher/build.sh   # → launcher/build/VesperHome.apk
```

Run the regression checks (also run by GitHub Actions on every push and PR):

```bash
SDK_JAR="$ANDROID_HOME/platforms/android-30/android.jar"
mkdir -p launcher/build/test-classes
javac -cp "launcher/build/classes:$SDK_JAR" -d launcher/build/test-classes launcher/tests/RefreshRegression.java
java -cp "launcher/build/test-classes:launcher/build/classes:$SDK_JAR" com.vesper.home.RefreshRegression
```

**Signing notes:**
- Local builds and forks automatically generate and sign with `launcher/local.keystore` (gitignored). If you already installed a Release APK, uninstall it once before switching to your own local build.
- Official Releases are signed directly with a private release key kept outside the repo (`launcher/make-release-key.sh` → `~/.config/vesper-kit/signing/`, wired to CI via `VESPER_RELEASE_KEYSTORE` and `VESPER_RELEASE_PASS`) — never with the public upstream key.
- Coming from the original **Horizon Home**? Vesper uses `com.vesper.home`, so it installs alongside Horizon with fresh settings — just uninstall Horizon afterward so they don't fight over the Home button.

## Troubleshooting

- **"unauthorized" in ADB:** accept the *Allow debugging* prompt on the TV and tick *Always allow*.
- **Android 11+ Wireless debugging:** pair once with `adb pair <ip>:<pair-port>` or `windows/pair-device.bat` (the port can change after a reboot).
- **Phone setup QR page won't load / times out:** make sure your phone is on the **same Wi-Fi** as the TV (not a guest network), with mobile data and any VPN turned off. On iPhone with Chrome, allow **Local Network** under *Settings → Privacy & Security → Local Network* (or open the URL in Safari). You can also press **Type TMDB key on TV** in the QR dialog.
- **Weather doesn't show:** set your city manually in **Settings → More appearance options → Weather location** (or from Phone setup (QR)) — useful if your ISP or ad-blocker blocks IP geolocation.
- **Continue watching is empty:** it follows whichever Nuvio Arc profile is active; switch profiles in Nuvio and Home catches up in a couple seconds.
- **Home button opens Google TV again:** force-stopping Vesper turns off its accessibility service — turn **Vesper Home button** back on via **Settings → Device & Live TV → Home button (Accessibility)** (no PC needed), or run `mac/use-vesper-home.command` / `windows/use-vesper-home.bat`.

## Credits & licence

MIT licence — see [`LICENSE`](LICENSE).

- Built on [Horizon Home Kit](https://github.com/jyotiprakash101/horizon-home-kit) by jyotiprakash101 (MIT).
- Visual inspiration from [Veil](https://github.com/trbrnt/Veil) by trbrnt (separate codebase, same calm dark-glass vibe).
- Film/series data and artwork from [TMDB](https://www.themoviedb.org). *This product uses the TMDB API but is not endorsed or certified by TMDB.*
- Weather & location: [Open-Meteo](https://open-meteo.com), [ipapi.co](https://ipapi.co), [GeoJS](https://www.geojs.io), and [ipwho.is](https://ipwho.is).
- Watching: [Nuvio](https://nuvio.tv) / Nuvio Arc.
- Live TV listings & guides: [iptv-org](https://github.com/iptv-org), [Free-TV/IPTV](https://github.com/Free-TV/IPTV), [AdeelWajid/iptv_validated_list](https://github.com/AdeelWajid/iptv_validated_list), [i.mjh.nz](https://github.com/matthuisman/i.mjh.nz), [epg.pw](https://epg.pw), and epgshare01.
- Font: Manrope (SIL Open Font License 1.1).

Not affiliated with NVIDIA, Google, XGIMI, TMDB, Nuvio, or any streaming service. Doesn't host any video — just shows metadata from keys you provide and opens apps already on your TV.
