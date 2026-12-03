# Vesper Home Kit

A calm, ad-free, cinematic home screen for Android TV, built and tested on the **NVIDIA Shield TV**. Full-screen film art, frosted-glass controls, your own apps in a small dock, and nothing sponsored. Built around [TMDB](https://www.themoviedb.org) for artwork and [Nuvio](https://nuvio.tv) for watching.

The kit is the launcher (`launcher/`, about 300 KB, plain Java, no Gradle) plus Mac and Windows scripts that install it over your home network and tidy up the Shield. Every change has an undo.

**Version 1.0.0** · MIT licence (see [Credits & licence](#credits--licence)) · no accounts, no telemetry

![Vesper Home](screenshots/v4-home.png)

▶️ **[Watch the demo](screenshots/vesper-demo.mp4)** (2:24, recorded on a Shield TV Pro): the spotlight with "Because you watched", a details sheet, a director's filmography with filters, More like this, search for apps, films and people, the dock menu and All apps, the shelves, a streaming service page, all eight themes, and the weather and seasonal effects.

## What's new in this fork

Vesper Home is a fork of [Horizon Home Kit](https://github.com/jyotiprakash101/horizon-home-kit), renamed because it has grown into its own launcher. The original kit gave Android TV an ad-free home screen around Nuvio, a Live TV guide and Windows install scripts, made for XGIMI projectors. This fork keeps the Live TV guide and the scripts and rebuilds the home screen for the NVIDIA Shield. Everything below is new or reworked; the [What it does](#what-it-does) section has the details.

**A new home screen**
- Full-screen film and series art with the official title logo. Titles come from TMDB's trending, new and popular lists, plus "Because you watched …".
- A floating glass dock with up to six of your apps, a Live TV tile that plays a muted channel, and All apps. Hold OK on an app to move, remove or hide it.
- Press Down and the shelves slide up: Continue watching (with time left and "done by"), your Watchlist and the streaming services.
- Continue watching follows Nuvio Arc live, within about two seconds. After a details page or an app, focus comes back to the tile you left.

**Explore without leaving Home**
- A details sheet for every title: rating, director, cast, trailers, More like this, Add to Watchlist and Open in Nuvio.
- Cast and director pages with a biography and a filmography you can filter.
- Search by voice or keyboard for films, series, actors, directors and your apps. Voice search also works on Android TV 11: it listens right inside the search panel.
- Pages for 21 streaming services (Top 10, popular, new, top rated) from TMDB's streaming data.

**Look and feel**
- Liquid-glass panels and menus, eight themes, and an accent colour that can follow the artwork.
- Atmosphere: light snow, rain and other effects that follow the live weather, or a fixed mood.
- Evening mode, ambient mode and a sleep timer with a countdown chip.
- Settings in a paged glass drawer, every switch on the TV itself. Changes to the Shield ask first and say how to undo them.

**Fixes for common Shield annoyances**
- The Home button always opens Vesper, and **two quick presses still open recent apps, holding it opens All apps**. Most launchers that take over Home lose both.
- **An off switch for the remote's Netflix button** (Settings → Device & Live TV). NVIDIA's own settings have none.
- **Settings → Storage**: free space, one press to clear every app's cache (you stay signed in), and the biggest apps. Useful on the 16 GB Shield.
- All apps is grouped into Watch, Play, Listen, Tools and Everything else, with hide, pin and dock order. SmartTube, VRT MAX, VTM GO and GoPlay sort under Watch.
- No ads, no sponsored rows, no account, no telemetry.

**Safer installs and updates**
- A Mac toolkit: install, roll back to any earlier version, a read-only health check (also weekly), ad blocking, switching off unused apps, clearing caches. Each script asks first and has an undo.
- Your own signing key. The original kit signs every build with a shared key that is in the repository, so anyone can make an APK that installs over yours. Here your builds are signed with a key made on your computer, and releases with a private key that isn't in the repo.
- 38 regression checks, run by GitHub Actions on every push.

**Recent fixes**: confirm dialogs no longer open behind the Settings drawer, and focus goes back where you were after closing one. The volume keys keep working while you move an app in the dock. Changing the theme no longer blanks Home or brings back the greeting: the artwork and title stay, the shading fades to the new colours, and focus stays on the Settings button.

## Screenshots

| | |
|---|---|
| ![Shelves](screenshots/v4-shelves.png)<br>**Shelves**: Continue watching with time left and "done by", your Watchlist, streaming services | ![Service page](screenshots/v4-service.png)<br>**Streaming service pages**: Top 10, popular, new and top-rated rows for 21 services |
| ![Details](screenshots/v4-details.png)<br>**Details**: title logo, rating, director, cast, trailers, More like this | ![Person page](screenshots/v4-person.png)<br>**Cast and director pages**: biography and filmography with filters |
| ![Settings](screenshots/v4-settings.png)<br>**Settings**: a paged glass drawer | ![Search](screenshots/v4-search.png)<br>**Search**: voice or keyboard, films, series, people and your apps |
| ![All apps](screenshots/v4-all-apps.png)<br>**All apps**: grouped, with hide, pin and dock order | ![TV guide](screenshots/06-tv-guide.png)<br>**Live TV guide** (optional): filters by country, category and language |

## What it does

### Home

- **Spotlight.** The whole screen is film or series art, with the official title logo instead of plain text. Titles come from TMDB's trending, new and popular lists and are labelled that way. The first one can be "Because you watched …", picked from the last grown-up title in your Continue watching.
- **Spotlight controls.** Left and Right on **More info** step through the titles. They only change by themselves while More info has focus, so the picture never moves under you while you use the dock. In Settings you pick films, series or both, a minimum rating, and how often the title changes.
- **Top bar.** Just Search and Settings, the clock (12 or 24 hour) and a small weather capsule.
- **Cinema Dock.** A floating glass dock with up to six apps, a Live TV tile and All apps. The name of the focused app shows under the dock.
  - Hold OK on an app for its menu: **Move left or right**, **Remove from dock**, **Hide app**, **App info**.
  - Move mode: the app gets a coloured ring, Left and Right move it, OK or Back puts it down. The order is saved straight away.
  - Removing or hiding an app leaves its place empty. No other app jumps in to fill the gap.
  - Focus stays in the dock at both ends instead of jumping up to the top bar.
- **Live TV tile.** With the Live TV add-on set up, the tile plays a muted live channel behind it.
- **Shelves.** Press Down from the dock and the shelves slide up:
  - **Continue watching** from Nuvio: newest first, with "48 min left · done by 22:15". Duplicates, very short films and anything untouched for 90 days are left out. Children's titles go to the end under a small "Kids" label.
  - **Watchlist**: titles you saved from any details page, with a progress bar when you've started them.
  - **Streaming services**: one glass tile per service, in that service's colour when focused.
- **Live updates.** When Nuvio changes what you're watching, Continue watching redraws within about two seconds, even while Home is on screen.
- **Focus comes back where you left it.** After a details page, a search result or an app, you're returned to the same tile, or the nearest one if the row changed.

### Explore

- **Details** for any title: logo, TMDB rating, year, runtime, genres, a synopsis you can expand, a Director button, the top cast with photos, YouTube trailers, five More like this titles, Add to Watchlist, and Open in Nuvio. Back takes you to the title you came from.
- **Cast and director pages** with a biography and the full filmography, filtered by All, Movies, Series or Directing. Every poster opens its own details, as deep as you like.
- **Search** by voice (the mic button on the Shield remote) or keyboard. It finds films, series, actors, directors and your installed apps, and remembers recent searches. Back from a result returns to the results. Voice search listens inside the search panel, so it also works on Android TV 11, where the system's own voice screen didn't hand its results back to Vesper. The first time, allow Vesper to use the microphone (`mac/build-and-install.command` does this for you).
- **Streaming service pages** for Netflix, Apple TV+, Prime Video, Disney+, HBO Max, Hulu, Paramount+, Peacock, AMC+, Crave, Criterion Channel, MUBI, Shudder, Starz, MGM+, Crunchyroll, Discovery+, Curiosity Stream, MagellanTV, Hayu and Pluto TV. Each has Top 10, popular and new films and series, and top rated, from TMDB's streaming-provider data. Titles open in Nuvio.

### Look and feel

- **Liquid glass** panels, pills and menus that stay readable over bright artwork.
- **Eight themes**: Ember, Veil, Aurora, Haze, Glacier, Bloom, Mono and Gilded. Optionally the accent colour follows the artwork on screen.
- **Atmosphere** (optional): a light effect over the artwork that follows the live weather where you are, or a fixed mood: Christmas, Storm, Cosy, Cinema night, Autumn or Special days. It runs smoothly and never freezes when you press keys.
- **Evening mode.** After sunset the artwork dims and warms a little and the spotlight slows down.
- **Ambient mode** (off by default; after 5–30 minutes idle): the interface fades out, cinema stills crossfade every minute, and a dimmed clock with the weather moves gently around the screen.
- **Sleep timer.** Set it in Settings. A small chip in the top bar shows the time left and offers +15 min, +30 min and Cancel. A restart of the Shield cancels it.
- **Smaller touches**: poster labels (off, on focus, always), screen edge margin for TVs that crop, classic layout with an apps row instead of the dock, brighter service backdrops, and a Settings drawer split into pages so nothing is cramped.

### Shield and remote

- **The Home button always opens Vesper.** A small accessibility service watches only the Home key and which app comes to the front. It never reads what's on screen. If Google TV's own home screen ever comes up, it's replaced. Switch back to Google TV any time in Settings → Device & Live TV, or with the undo scripts.
- **Recent apps and All apps from the Home button.** Press Home twice quickly for the Shield's recent apps, where you can switch to or close an app. Hold Home for All apps. Other launchers that take over the Home button usually lose these.
- **Disable the Netflix button, if you want.** On the Shield remote, NVIDIA's firmware handles the Netflix button before any app can see it, and the Shield has no setting to turn it off. Vesper adds one: **Settings → Device & Live TV → Disable Netflix button**. It switches the Netflix app off (your sign-in and data are kept), so the button tries to open Netflix's Play Store page instead, and Vesper sends you straight back to the app you were in. Turn the switch off again and Netflix comes back. Vesper itself ignores the button, so it never opens or starts whatever has focus. The first time, the Shield asks you to allow network debugging for Vesper; choose Always allow. From a Mac, `mac/netflix-off.command` and `mac/netflix-on.command` do the same.
- **Free up space** (Settings → Storage): how much room is left, one press to clear every app's cache (you stay signed in everywhere), and the biggest apps, each opening its App info. Handy on the 16 GB Shield, which warns about low space as apps grow.
- **Device settings in one place**: ad and tracker blocking (NextDNS), faster animations, Google TV's recommendation service on or off, which home screen to use, network, and the Shield's own settings.
- **All apps**, grouped into Watch, Play, Listen, Tools and Everything else, with hide and show, pin to the dock, and chips to change the dock order.

### Live TV (optional)

`livetv-addon/` is a small Cloudflare Worker you host yourself for free. It gathers about 15,500 free live channels from public lists, with their programme guides. Vesper then shows:

- a TV guide with filters by country, category, language and source, favourite channels, and "On now";
- a guide overlay on top of the playing channel;
- the live channel behind the Live TV tile on Home.

It can also be added to Nuvio as an add-on. See [`livetv-addon/README.md`](livetv-addon/README.md).

## Install

You need:

- An Android TV device with network debugging. Built and tested on the **NVIDIA Shield TV Pro** (Android 11). The upstream kit was made for XGIMI projectors and that code is still there, but this fork hasn't been tested on them.
- A free [TMDB API key](https://www.themoviedb.org/settings/api) for artwork, logos, details and search.
- [Nuvio Arc](https://nuvio.tv) for Continue watching and playback (optional; Home works without it).

On the Shield, turn on **Settings → Device Preferences → About → Build** (press seven times), then **Developer options → Network debugging**.

### Mac

1. Install ADB: `brew install --cask android-platform-tools`. To build the launcher yourself you also need JDK 17 and the Android SDK (`build-tools;34.0.0`, `platforms;android-30`).
2. Put your Shield's address and keys in `~/.config/vesper-kit/config.env`. This file stays on your Mac, outside the repo:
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
   Already have `windows/config.bat`? `mac/migrate-config-local.command` moves it there.
3. Run `mac/build-and-install.command`. It builds the launcher, installs it, sends your keys to it over ADB, makes it the home screen and turns on the Home-button service.

### Windows

1. Download `VesperHome.apk` from **Releases → latest** into `windows/`.
2. Run `windows/get-adb.bat`, then `windows/find-projector.bat` (or `windows/pair-device.bat` for Wireless debugging on Android 11 and later).
3. Run `windows/setup-config.bat` to save your device address and keys in `windows/config.bat` (never committed).
4. Run `windows/install-vesper.bat`.

Prefer to be guided? Give Claude this repository and say *"Set up Vesper Home Kit on my TV using SETUP-WITH-CLAUDE.md"*. See [`SETUP-WITH-CLAUDE.md`](SETUP-WITH-CLAUDE.md).

Your keys never leave your computer and TV: they go from the config file to the launcher over your own network, through a channel only ADB can use.

## Mac toolkit

Double-click any of these in `mac/`. Each says what it will change, and asks first.

| Script | What it does | Undo |
|---|---|---|
| `build-and-install` | Build, install and set up Vesper Home | `use-original-home`, `uninstall-vesper` |
| `vesper-rollback` | Put an earlier version back (from the rename to Vesper onward), keeping your settings, watchlist and dock | run it again with a newer version |
| `use-vesper-home` / `use-original-home` | Switch the home screen and Home button between Vesper and Google TV | each other |
| `restart-vesper` | Restart Vesper and show Home | |
| `health-check` | Read-only check that everything is still in place: home screen, Home-button service, Nuvio, DNS, storage, keys | |
| `weekly-check-on` | Run the health check every Sunday and notify you only if something's wrong | `weekly-check-off` |
| `ad-block-on` | Encrypted DNS with NextDNS: ads and trackers blocked for every app | `ad-block-off` |
| `apps-off` | Switch off apps you never use (list in `unused-apps.txt`); their data is kept | `apps-on` |
| `netflix-off` | Switch off Netflix so the remote's Netflix button stays quiet (same as the Settings switch) | `netflix-on` |
| `speed-up` | Faster menu animations, Google TV's recommendation service off | `undo-speed-up` |
| `free-up-space` | Clear every app's cache; logins and settings stay | |
| `picture-sound-check` | Read-only report of what the Shield sends to your TV and sound system | |
| `screenshot-tv` | Save a screenshot of the TV to your Desktop | |
| `type-on-tv` | Type text from your Mac into the selected field on the TV | |
| `reboot-shield` | Restart the Shield | |

If the Shield gets a new address after a router restart, the scripts try to find it on the network and tell you the new one.

## Windows toolkit

In `windows/`: `get-adb`, `find-projector`, `pair-device`, `setup-config`, `install-vesper`, `update-vesper`, `use-vesper-home`, `use-original-home`, `uninstall-vesper`, `ad-block-on` / `ad-block-off`, `speed-up` / `undo-speed-up`, and for XGIMI projectors `xgimi-power-full-off` / `xgimi-power-standby`.

## Privacy

Vesper has no account, no analytics and no crash reporting. It talks to:

- **TMDB**, with your own key, for artwork, logos, details, search and service lists;
- **Open-Meteo** and **ipapi.co** for the weather (your rough location comes from your IP address). Turn Weather off and neither is contacted;
- your own **Live TV worker** and **NextDNS**, only if you set them up;
- public image hosts for the animated service tiles, and YouTube when you play a trailer.

It reads Continue watching from Android's TV provider, where Nuvio publishes it. Nothing is uploaded.

## Build and test

No Gradle. `launcher/build.sh` compiles with JDK 17 and the Android SDK in a few seconds:

```bash
launcher/build.sh   # → launcher/build/VesperHome.apk
```

Then run the regression checks (38 checks; GitHub Actions runs them on every push and pull request):

```bash
SDK_JAR="$ANDROID_HOME/platforms/android-30/android.jar"
mkdir -p launcher/build/test-classes
javac -cp "launcher/build/classes:$SDK_JAR" -d launcher/build/test-classes launcher/tests/RefreshRegression.java
java -cp "launcher/build/test-classes:launcher/build/classes:$SDK_JAR" com.vesper.home.RefreshRegression
```

The version comes from `launcher/AndroidManifest.xml` (`versionName` 1.0.0 → `versionCode` 10000).

### Signing, forks and updates

Android only updates an app with an APK signed by the same key.

- **Your own build or fork** is signed automatically with a key made just for your computer (`launcher/local.keystore`, never committed). If Vesper from the Releases page is already on your TV, uninstall it once before installing your own build; your settings start fresh.
- **Coming from the original Horizon Home?** Vesper is a separate app (`com.vesper.home`), so it installs next to Horizon instead of over it and starts with fresh settings. Uninstall Horizon afterwards so the two don't both take the Home button.
- **Releases on this page** are signed with the maintainer's private key, which isn't in the repository. Only install APKs from Releases or ones you built yourself.

For maintainers: `launcher/make-release-key.sh` creates the release key in `~/.config/vesper-kit/signing/`, outside the repo. Back that folder up; without it no existing install can be updated. To let GitHub Actions publish signed releases, add three repository secrets: `VESPER_RELEASE_KEYSTORE` (base64 of `release.jks`), `VESPER_SIGNING_LINEAGE` (base64 of `lineage.bin`) and `VESPER_RELEASE_PASS`. Without them, CI still builds and tests but publishes nothing.

## What's in the repo

- `launcher/`: the launcher source, icons, the Manrope font, `build.sh`, signing scripts and the regression tests.
- `mac/`: the Mac scripts above.
- `windows/`: the Windows scripts above.
- `livetv-addon/`: the optional Live TV worker.
- `nuvio/`: an optional Nuvio add-on list and home layout template.
- `screenshots/`: the pictures in this README.

## Troubleshooting

- **"unauthorized" from ADB.** Accept the *Allow debugging* prompt on the TV and tick *Always allow from this computer*.
- **Android 11+ with Wireless debugging.** Pair once with `adb pair <ip>:<pairing port>` or `windows/pair-device.bat`. The port can change after a restart.
- **Continue watching is empty.** It shows whatever the active Nuvio Arc profile is watching. Switch profile in Nuvio and Home follows within seconds.
- **The Home button opens Google TV.** Run `mac/use-vesper-home.command` (or `windows/use-vesper-home.bat`). Force-stopping Vesper makes Android turn its Home-button service off.

## Credits & licence

MIT licence, see [`LICENSE`](LICENSE).

- Forked from [Horizon Home Kit](https://github.com/jyotiprakash101/horizon-home-kit) by jyotiprakash101 (MIT), which this fork builds on throughout.
- The design is inspired by [Veil](https://github.com/trbrnt/Veil) by trbrnt, a private, ad-free launcher for Google TV: the calm dark look, glass pills and accents taken from the artwork. Vesper's code is written separately and contains none of Veil's.
- Film and series data and images: [TMDB](https://www.themoviedb.org). *This product uses the TMDB API but is not endorsed or certified by TMDB.*
- Weather: [Open-Meteo](https://open-meteo.com). Location: [ipapi.co](https://ipapi.co).
- Watching: [Nuvio](https://nuvio.tv) and Nuvio Arc.
- Live TV data: [iptv-org](https://github.com/iptv-org), [Free-TV/IPTV](https://github.com/Free-TV/IPTV), [AdeelWajid/iptv_validated_list](https://github.com/AdeelWajid/iptv_validated_list), Samsung TV Plus, Pluto TV and Roku listings via [i.mjh.nz](https://github.com/matthuisman/i.mjh.nz), [epg.pw](https://epg.pw) and epgshare01.
- Font: Manrope, SIL Open Font License 1.1.

Not affiliated with NVIDIA, Google, XGIMI, TMDB, Nuvio or any streaming service. The kit hosts no video. It shows information from services you set up yourself and opens apps already on your TV.
