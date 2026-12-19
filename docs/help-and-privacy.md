# Vesper Home · Help, setup and privacy

Device setup, troubleshooting, privacy details and acknowledgements for Vesper Home 1.8.2. Return to the [README](../README.md), or see [Features and Live TV](features.md) and [Build and tools](build-and-tools.md).

## Install from a computer

Most people install Vesper straight on the TV with Downloader code **`4975548`** (see [Set up your TV](../README.md#install)). If you prefer ADB from a computer, use the scripts below. For a locked Home button on Android 13 and newer you no longer need one: [your phone unlocks it](#unlock-the-home-button-with-your-phone).

<details>
<summary><b>From a Mac (ADB toolkit)</b></summary>

<br>

Turn on **Network debugging** on the Shield first: *Settings → Device Preferences → About*, click *Build* 7 times, then *Developer options → Network debugging*.

1. Install ADB (no JDK or Android SDK needed):
   ```bash
   brew install --cask android-platform-tools
   ```
2. Download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest) into `windows/` (or the repo folder).
3. Save your TV’s address and keys in `~/.config/vesper-kit/config.env`, outside the repo:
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

To build from source instead, run `mac/build-and-install.command` (see [Build and test](build-and-tools.md#build-and-test)).

</details>

<details>
<summary><b>From Windows</b></summary>

<br>

These scripts come from the original kit and have not been tested since the rename; please open an issue if one misbehaves.

1. Download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest) into `windows/`.
2. Run `windows/get-adb.bat`, then `windows/find-projector.bat` (or `windows/pair-device.bat` for Wireless debugging on Android 11+).
3. Run `windows/setup-config.bat` to save your TV’s address and keys in `windows/config.bat` (not committed).
4. Run `windows/install-vesper.bat`.

</details>

The install scripts send your keys straight from your computer to your TV over local ADB, and Vesper only uses each key with its own service (TMDB, NextDNS or your Live TV worker). If you want guided computer setup, [`SETUP-WITH-CLAUDE.md`](../SETUP-WITH-CLAUDE.md) is an optional runbook for Claude.

## Updating and going back

- **From v1.6.0 onwards:** with **Check for updates** on (**Settings → Backup & updates**), Vesper checks GitHub at most once a day and offers each new version once on Home. Choose **Install now** to start the download (Android asks you to confirm installation, and the first time to allow **Install unknown apps** for Vesper Home), or come back to it in Settings.
- **Manual updates from v1.4.0 onwards:** open **Settings → Backup & updates → About & updates** and choose **Install now**.
- **Manual updates on v1.3.3:** open **Settings → Device & Live TV → About** and choose **Install now**.
- **Earlier versions (or any version):** enter code **`4975548`** in Downloader and install. Your settings stay either way.
- **Returning to your original launcher:** on Google TV or Android TV with Google’s launcher, open **Settings → Device & remote → Uninstall Vesper**. Vesper checks that Google Home is back before opening Android’s uninstall prompt; if the restore check fails, follow Vesper’s recovery prompt (Network debugging may be needed if Google Home is still disabled). On stock Fire TV, use **Settings → Device & remote → Uninstall Vesper** too, or remove it through the TV’s app settings; Amazon’s Home is always there. On other TVs without Google’s launcher, make sure another launcher handles Home first, then remove Vesper through the device’s app settings. From a computer, you can also run `mac/use-original-home.command` or `windows/use-original-home.bat` (or `uninstall-vesper`).

## Privacy

No Vesper account, no analytics, no crash reports. These are the network requests Vesper makes, or triggers through Android:

| Service | When | What for |
|---|---|---|
| **TMDB** (your own key) | Always | Artwork, logos, details, search and service rows. Your Continue watching titles are looked up too, for their artwork, sorting and “Because you watched…” picks. |
| Fallback catalogue (`7a82163c306e-stremio-netflix-catalog-addon.baby-beamup.club`) | Only without a TMDB key, or when TMDB returns no rows | Streaming service rows |
| **Open-Meteo**; **ipapi.co**, **geojs.io**, **ipwho.is** | While Weather is on. The IP lookups are skipped when you set a city (**Settings → Home & ambient → Weather location**). | Forecast and location |
| Android speech recognition | When you use voice search | Your TV’s speech provider (Google on Shield) may send the audio to its servers |
| GitHub and Wikimedia | Showing service tiles | Service logos and covers |
| Your YouTube app (YouTube, SmartTube, TizenTube Cobalt…) | When you open a trailer | The trailer |
| GitHub Releases API | At most once a day while **Check for updates** is on (toggleable in **Settings → Backup & updates**), or when you tap **About & updates** | Checking for a newer version (and downloading the verified APK when you tap **Install now**) |
| Your Live TV worker (and its channel data on GitHub), NextDNS | Only if you set them up | Free channels and guides; DNS ad blocking |
| Your playlist and guide links | Only if you add a playlist: daily, 30 minutes after a failed download, and on **Reload now**; streams and logos when you watch or preview | Your channels |
| Your add-ons | Only if you add one: its manifest daily, picked lists (for the Watchlist shelf or the spotlight) about every 30 minutes while Home is open (about every 5 minutes after a failure) and when you reload the add-on, channel lists when you open them in the guide, guides for the channels in focus, streams when you watch | Channels, guides and lists |

- **Vesper Home button** (an accessibility service) watches the remote’s buttons so it can act on Home and on the buttons you gave a job. It also opens recent apps or puts the TV to sleep when you choose it or set a timer in Vesper (**Bedtime** does that every day). It can’t read the screen, and nothing it sees leaves the TV.
- **Continue watching** comes from Android’s TV provider on the TV itself (where Nuvio, VesperTV, Jellyfin apps and other compatible TV apps write it).
- **Phone setup** runs a small web server on your local network only while its QR code is open. A fresh random token protects it, and it closes when you press Done. Your phone only talks to the TV; the TV then checks what you enter where it needs to: a TMDB key with TMDB, a weather city with Open-Meteo, and a new add-on with that add-on. A backup goes straight from the TV to your phone, and a restore straight back.
- **Backups and secrets:** TMDB keys, NextDNS keys, private playlist links and add-on links stay out of backup files unless you explicitly include them (and can then be locked with an AES-256 passphrase). Wallpapers and the TV-only **Hide setup checklist** preference are not included in backups.

<a id="unlock-the-home-button-with-your-phone"></a>

## Unlock the Home button with your phone

On Android 13 and newer, Android locks **Vesper Home button** when Vesper wasn't installed from a store. Vesper's phone page unlocks it, without a computer:

1. On the TV, open **Settings → Backup & updates → Setup checklist → Home button**, choose **With your phone** and scan the code.
2. On the phone, under **Home button**, tap **Open on the TV**. The TV's developer options open. If **Enable developer options** is off there, switch it on first.
3. With the remote, go down to **Wireless debugging**, press **OK** and choose **Enabled**. Allow debugging if the TV asks.
4. Right below that, choose **Pair device with pairing code**. Leave the six digits on the screen.
5. Type the six digits on the phone and tap **Set up the Home button**.

Vesper unlocks its Home button, switches it on and switches Wireless debugging off again. It uses a key made for this one time and never saves it; what's left is an entry called *Vesper-Home* under the TV's paired devices, which you can remove. Your other accessibility services stay on.

- **Stay in Vesper until step 2 is done.** If you leave it, for example with Home, the phone can't open the TV's options any more. Open the QR code on the TV again and scan it.
- **It needs Wi-Fi.** On a TV with a network cable, connect Wi-Fi too if **Wireless debugging** won't switch on.
- **If you stop halfway, or it doesn't finish:** Wireless debugging can stay on. Vesper says so when it does; switch it off in the TV's developer options.
- **Tried on:** a Chromecast with Google TV (Android 14) and Google's Android TV 14 emulator. Other brands can name or place the menus differently. If yours does, [tell us](https://github.com/KC900/vesper-home/issues).
- **Not on a Fire TV:** Amazon keeps the Home button.
- **Back to the TV's own home screen:** switch **Vesper Home button** off in the TV's Accessibility settings. These steps don't change the TV's default home app. If you made Vesper the default yourself and Home still opens it, choose the TV's own home screen again in the TV's settings.

## Troubleshooting

- **ADB says “unauthorized”:** accept *Allow debugging* on the TV and tick *Always allow*.
- **Wireless debugging (Android 11+):** pair once with `adb pair <ip>:<pair-port>` or `windows/pair-device.bat`. The port can change after a reboot.
- **The phone setup page won’t load:**
  - Put the phone on the **same Wi-Fi** as the TV (not a guest network) and turn off mobile data and any VPN.
  - With Chrome on iPhone, allow **Local Network** in *Settings → Privacy & Security*, or use Safari.
  - Or press **Type TMDB key on TV** in the QR dialog.
- **No weather:** set your city in **Settings → Home & ambient → Weather location**. Some providers and ad blockers block IP location.
- **Continue watching is empty:** check that **Continue watching access** is allowed under **Settings → Backup & updates → Setup checklist** (this path still works even if you hid the checklist from the main Settings menu): it lets Vesper read Nuvio, VesperTV, Jellyfin apps and other TV apps that share their Continue watching with Android (Stremio does not, as of version 1.14). With Nuvio Arc, the row follows Nuvio’s active profile; switch profiles in Nuvio and Home catches up in a few seconds.
- **VesperTV isn’t under Open with… or Player app:** it needs VesperTV 1.0.77 or newer, for now a test build. [How to get it](../README.md#with-vespertv).
- **A plain screen says “Vesper Home kept stopping”:** Home stopped three times within five minutes, so Vesper shows your apps by name with **Android settings**, **Vesper settings** and **Try Vesper again** instead. *Try Vesper again* gives you one attempt. If it comes back, look for an update in **Vesper settings → Backup & updates → About & updates** (another version of Vesper brings Home back by itself), or undo what you changed last in Vesper settings. The last line on that screen says where Home stopped; add it to a bug report. Nothing is sent anywhere.
- **The Home button opens Google TV again after an update:** on Android 13 and later, updating from 1.7.1 or older with **Install now** switches **Vesper Home button** off and locks it, and so can installing with Downloader. [Unlock it with your phone](#unlock-the-home-button-with-your-phone). From 1.7.2 on, an update leaves it on.
- **The Home button opens Google TV again:** force-stopping Vesper turns its Home-button service off. Turn **Vesper Home button** back on in **Settings → Device & remote → Home screen & button**, or run `mac/use-vesper-home.command` / `windows/use-vesper-home.bat`.
- **The Home button never switches to Vesper:**
  - **Android TV and Google TV (Android 13+):** if **Vesper Home button** is greyed out as a *restricted setting*, or turns straight back off, [unlock it with your phone](#unlock-the-home-button-with-your-phone). From a computer connected with ADB it works too: `adb shell appops set com.vesper.home ACCESS_RESTRICTED_SETTINGS allow`. Then switch **Vesper Home button** on in the TV’s Accessibility settings. Or let `mac/use-vesper-home.command` / `windows/use-vesper-home.bat` do both. Without Network debugging, which Google TV 13+ doesn’t have, **Settings → Device & remote → Home screen & button** takes you to the phone steps, and for going back to the TV’s Accessibility settings.
  - **Fire TV:** Fire OS has no default home app setting, and Amazon blocks apps from taking over the Home button, so Home always opens Amazon’s home screen. Vesper still works as an app: open it from **Your Apps & Channels** and move it to the front of the row. **Remote buttons** need the Home button service, which a Fire TV’s settings don’t list; advanced users can switch it on from a computer ([What works on each TV](../README.md#what-works-on-each-tv)).

## Credits and licence

Vesper started as a fork of [Horizon Home Kit](https://github.com/jyotiprakash101/horizon-home-kit) by jyotiprakash101 (MIT), which was built around an XGIMI projector. After reworking nearly all of Home, Settings, search and details, and adding the Shield fixes and the Mac toolkit, it became its own launcher. The optional Live TV guide and the Windows scripts still come from the original kit.

- **Veil:** parts of Vesper are based on [Veil](https://github.com/trbrnt/Veil) by trbrnt (GPL-3.0), by way of Horizon Home Kit: the themes and their colours, the base text, ink and glass values, and the first versions of the colour taken from artwork and of the Home button service.
- **Film and series data and artwork:** [TMDB](https://www.themoviedb.org). *This product uses the TMDB API but is not endorsed or certified by TMDB.*
- **Weather and location:** [Open-Meteo](https://open-meteo.com), [ipapi.co](https://ipapi.co), [GeoJS](https://www.geojs.io) and [ipwho.is](https://ipwho.is).
- **Watching:** [Nuvio](https://nuvio.tv), Nuvio Arc and [VesperTV](https://github.com/NoXqc/VesperTV).
- **Live TV listings and guides:** [iptv-org](https://github.com/iptv-org), [Free-TV/IPTV](https://github.com/Free-TV/IPTV), [AdeelWajid/iptv_validated_list](https://github.com/AdeelWajid/iptv_validated_list), [i.mjh.nz](https://github.com/matthuisman/i.mjh.nz), [epg.pw](https://epg.pw) and epgshare01.
- **Font:** Manrope (SIL Open Font License 1.1).

Licence: GPL-3.0, see [`LICENSE`](../LICENSE). The notices for Horizon Home Kit (MIT), Veil and the Manrope font are in [`NOTICE`](../NOTICE), and the font's licence is in [`OFL-Manrope.txt`](../launcher/assets/licenses/OFL-Manrope.txt). The app carries all three texts too. Not affiliated with NVIDIA, Google, XGIMI, TMDB, Nuvio, VesperTV or any streaming service. Vesper hosts no video: it shows metadata from keys you provide and opens apps already on your TV.
