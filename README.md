<div align="center">

<img src="screenshots/v6-spotlight.webp" alt="The Spotlight fills Home with film artwork above a small dock of apps" width="100%">

<br>

# Vesper Home

**An Android TV home screen you might leave on just for the pictures.**<br>
No ads, no tracking, no Vesper account.

<br>

[**Download Vesper Home**](https://github.com/KC900/vesper-home/releases/latest) &nbsp;·&nbsp; Downloader&nbsp;**4975548**

<sub>[Watch a minute of Vesper Home](https://raw.githubusercontent.com/KC900/vesper-home/main/screenshots/vesper-1.6.0.mp4) (15 MB) &nbsp;·&nbsp; [Set up your TV](#install) &nbsp;·&nbsp; [What’s new](CHANGELOG.md)</sub>

</div>

<br>

Vesper Home is a launcher for Android TV 8+, Google TV and NVIDIA Shield. Film artwork fills the screen, with your own apps in a small dock along the bottom.

Press **OK** on a film to see its page. From there you can open it in [Nuvio](https://nuvio.tv), Stremio or [VesperTV](https://github.com/NoXqc/VesperTV) with your own sources. Vesper Home doesn’t play films itself.

You can try Vesper Home as an ordinary app before changing what the Home button does. You’ll need a free [TMDB API key](https://www.themoviedb.org/settings/api) for the artwork and film details.

[Live TV & lists](#make-it-yours) &nbsp;·&nbsp; [With VesperTV](#with-vespertv) &nbsp;·&nbsp; [Movie night](#movie-night) &nbsp;·&nbsp; [TV controls](#apps-and-tv-controls) &nbsp;·&nbsp; [Privacy](docs/help-and-privacy.md#privacy)

<br>

<p align="center">
  <img src="screenshots/v8-browse.jpg" alt="The Watchlist at the bottom of Home, with the focus ring on Dune: Part Two. The film fills the screen above it." width="100%">
  <br>
  <b>One shelf at a time.</b><br>
  <sub>Pause on <i>Dune: Part Two</i> and its artwork fills the screen.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-details.jpg" alt="Details for Dune: Part Two, with its cast, More from Dune and More like this" width="100%">
  <br>
  <b>What else has Denis Villeneuve made?</b><br>
  <sub>Select his name above the title to see his other films.</sub>
</p>

<br>

<a id="install"></a>
## Set up your TV

Vesper follows your TV’s language. Menus are available in English, Dutch, French, German, Italian, Spanish, Portuguese (Brazil) and Polish.

<a id="on-the-tv-recommended"></a>

1. On your TV, enter **`4975548`** in **Downloader by AFTVnews** and install (or download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest)).
2. Open **Vesper Home** and choose **Open setup checklist**. Add a free [TMDB API key](https://www.themoviedb.org/settings/api) by scanning the QR code with a phone on the same Wi-Fi — or press **Type TMDB key on TV**, or [set up from a computer](docs/help-and-privacy.md#install-from-a-computer).
3. Choose whether to set Vesper as your **Default home app**, switch on **Vesper Home button** in Accessibility, and allow **Continue watching access**. You can return to the checklist any time under **Settings → Backup & updates → Setup checklist**.
4. Ambient is off by default. To let the controls fade away, pick a delay under **Settings → Home & ambient → Ambient mode after**.

On **Android 13 and newer**, Android locks the Home button for apps from outside a store. If your TV offers **Wireless debugging**, your phone can unlock it, without a computer: choose **With your phone** at that step. [How it works](docs/help-and-privacy.md#unlock-the-home-button-with-your-phone). On **stock Fire TV**, open Vesper as an app from **Your Apps & Channels** — the Home button still opens Amazon’s screen. [Device help and recovery](docs/help-and-privacy.md#troubleshooting)

**Going back?** On Google TV or Android TV with Google’s launcher, start with **Settings → Device & remote → Uninstall Vesper**. On stock Fire TV, remove Vesper from the TV’s app settings.

<a id="what-works-on-each-tv"></a>
<details>
<summary><b>What works on each TV</b></summary>

<br>

| | Android TV and Shield | Google TV | Fire TV |
|---|---|---|---|
| Home, Search, Live TV, profiles, Settings | Yes | Yes | Yes, opened as an app |
| Vesper’s menus in your language | Yes | Yes | Yes |
| The Home button opens Vesper | Yes (Android 13+: unlock it once with your phone, if the TV has Wireless debugging) | Yes (Android 13+: unlock it once with your phone, if the TV has Wireless debugging) | No: Amazon keeps the Home button |
| Remote buttons with a job | Yes | Yes | Not from the TV’s settings (see below) |
| Turn off, sleep timer and Bedtime | Yes, with **Vesper Home button** (Android 9+) or Network debugging on | Yes, with **Vesper Home button** on | Not from the TV’s settings (see below) |
| Ambient as the TV’s own screensaver | Yes: pick **Vesper Ambient** in the TV’s screensaver settings | Yes: **Use Vesper’s Ambient** (needs network debugging or a computer) | No: Amazon’s Ambient Experience shows its own. Ambient still comes on over Vesper’s Home |

**Fire TV, for advanced users:** Fire TV’s Accessibility settings don’t list Vesper’s **Home button** service, but a computer with ADB can switch it on. **Remote buttons** then work; the Home button still opens Amazon’s home screen. Seen working on a Fire TV Stick 4K with Fire OS 8. Turning the TV off uses the same service (Fire OS 7 or newer) and hasn’t been tried on a Fire TV yet. Amazon doesn’t offer this, so a Fire OS update may switch it off again.

Look first, and write both answers down. These lines change nothing:

```bash
adb shell settings get secure enabled_accessibility_services
adb shell settings get secure accessibility_enabled
```

**Does the first answer name a service,** such as a screen reader? Skip the next block: it would switch that service off. Keep it in front of Vesper’s, with a colon between them: `adb shell settings put secure enabled_accessibility_services FIRST_ANSWER:com.vesper.home/com.vesper.home.HomeButtonService`, then `adb shell settings put secure accessibility_enabled 1`.

**Only if the first answer is `null` or empty:**

```bash
adb shell settings put secure enabled_accessibility_services com.vesper.home/com.vesper.home.HomeButtonService
adb shell settings put secure accessibility_enabled 1
```

**To undo,** put both answers back with the same two `put` lines, `enabled_accessibility_services` first. For an answer that was `null` or empty, use `adb shell settings delete secure` and the setting’s name instead.

</details>

<a id="what-you-get"></a>
## Make it yours

Bring your own channels to the TV guide and your favourite film lists to the Watchlist shelf. Each person can choose a backdrop and come back to their own shows.

To open the phone page, go to **Settings → Backup & updates → Phone setup & backup (QR)** on the TV. Scan the code with a phone on the same Wi-Fi.

<a id="live-tv-optional"></a>
<details>
<summary><b>Set up Live TV</b></summary>

Open **Settings → Apps & Live TV → Open TV guide**. Choose a country at the top to browse public channels without a playlist or a server of your own.

On the Cinema Dock, pause on **Live TV** for a muted preview when available. Press **OK** during the preview to watch that channel. While watching, press **OK** to see what else is on, or **Back** for the full guide. Hold **OK** on a channel in the guide to add it to your favourites or try another link when available.

- **Missing the tile?** Turn on **Settings → Apps & Live TV → Live TV on Home**.
- **Using a TV add-on?** On the phone page, paste its Stremio-compatible link ending in `manifest.json` under **Add-ons** and choose **Add add-on**. Its channel lists appear in the guide’s country selector.
- **Watch TV in another app?** **Settings → Apps & Live TV → Live TV opens** sends the Live TV tile there instead, such as Nuvio, VesperTV or another IPTV app with its own guide.
- **Hosting your own [Live TV add-on](livetv-addon/README.md)?** On the phone page, open **Advanced (Live TV & NextDNS)**, enter the **Live TV add-on URL** and choose **Save settings**. To use it in Nuvio too, choose **Settings → Apps & Live TV → Install Live TV in Nuvio**.

[Full Live TV guide](docs/features.md#live-tv-optional)

</details>

<details>
<summary><b>Add your IPTV playlist (M3U) and guide</b></summary>

1. On the phone page, open **Advanced (Live TV & NextDNS)**. Paste your **M3U or M3U8** link into **My playlist**.
2. Add a **Guide (XMLTV) link** if you have one. Leave it blank to use the guide named in your playlist. Choose **Save settings**.
3. On the TV, open the Live TV guide and choose **My playlist** in the country selector.

Your playlist’s groups become categories in the guide. Vesper imports live channels only. A new link replaces the current playlist. Keep the link private as it may contain your login.

[Playlist formats, playback and troubleshooting](docs/features.md#live-tv-optional)

</details>

<details>
<summary><b>Your Watchlist and add-on lists</b></summary>

Open a title and choose **+ Watchlist** to save it to your profile. You can also bring in lists from Stremio-compatible add-ons without installing Stremio.

1. On the phone page, paste the link ending in `manifest.json` under **Add-ons** and choose **Add add-on**.
2. On the TV, open **Settings → Spotlight & feeds → Lists from add-ons**. Pick up to three lists for your profile and choose **Done**.
3. On Home, select **OK to switch** at the start of the Watchlist shelf to cycle through your lists, Watchlist and For you.

If a list stops refreshing, open **Settings → Spotlight & feeds → Add-ons** and select the add-on to see when it last worked or what went wrong.

</details>

<details>
<summary><b>Set up profiles for the family</b></summary>

Add people under **Settings → Profiles**. Choose an initial, one of 24 avatars or a photo from your phone. Switch from the avatar beside Search, or turn on **Ask who’s watching on wake**.

Each person gets their own Watchlist, For you picks, Continue watching, Live TV favourites, theme and content language. Switching Vesper profiles leaves the profile inside your player app alone.

<p align="center">
  <img src="screenshots/v5-profiles.png" alt="Who's watching? profile picker on Vesper Home" width="100%">
</p>

</details>

<details>
<summary><b>Layouts, themes and wallpapers</b></summary>

- **Cinema Dock or Classic.** Turn off **Settings → Home & ambient → Cinema Dock layout** for Classic. The dock shows one shelf at a time, with more room for the film; turn off **One shelf at a time** to bring them all up together. Classic keeps every row on screen. You can put apps first, show titles and years on posters, or adjust the screen margins if your TV cuts off the edges.
- **Colour and motion.** Pick one of eight glass themes in **Look & feel**. Let **Look & feel → Colours from artwork** tint the glass as you browse. **Reduced motion** in Look & feel stops the drifting background, zoom and gliding focus ring.
- **Finish.** At the top of **Settings → Look & feel**, pick what buttons and panels are made of under **Finish**: **Frost** (dark glass), **Crystal** (clear glass) or **Basalt** (dark stone). On Android 10 and newer, Crystal’s edges bend the picture behind them.
- **Size.** Under **Home & ambient → Interface size**, make text, cards and the dock **Compact**, **Normal** or **Large**. Large needs the Cinema Dock.
- **Your pictures.** Upload up to 20 wallpapers from your phone. Each profile can choose **Look & feel → Backdrop → Your wallpapers**. The pictures are shared across the TV.
- **Icons.** Select an **Icon pack** under **Look & feel** or upload individual icons from your phone, even for Live TV, All apps and Settings.

[More ways to personalise Home](docs/features.md#look-and-feel)

</details>

## Movie night

Pick up last night’s episode or follow a familiar face from one film to the next. After sunset, Evening mode warms the colours and dims the artwork. The sleep timer can even leave a few minutes for the credits.

<details>
<summary><b>Search by voice or browse 22 services</b></summary>

Can’t remember the title? Say an actor’s name in **Search** or type it. Open their filmography and pick a poster. Search also finds directors, films, series and installed apps.

- **Streaming services** lets you browse 22 catalogues. Rows such as Top 10 and new releases vary by service and region. Hold **OK** on a service to pin it to the front or hide it.
- **Details** can show a trailer, an age rating, when a film comes home or when the next episode airs. Films in a collection appear together before similar titles.

Vesper helps you find the film. You bring your own player, sources and subscriptions.

</details>

<details>
<summary><b>Tune Spotlight, language and region</b></summary>

In **Settings → Spotlight & feeds**, pick films, series or both, set a minimum rating and choose how often titles change. **Change title every** rotates the current selection while **More info** has focus. **New titles every** brings in a fresh selection at set times: every 6 hours means 0:00, 6:00, 12:00 and 18:00.

**Titles from** decides where those titles come from: **Vesper’s picks**, or a list of your own: **Continue watching**, your **Watchlist**, or one film or series list from your add-ons. Spotlight follows your list in order, skipping duplicates and titles without a picture. The rating and type filters and For you don’t apply. If there’s nothing to show, Spotlight falls back to **Vesper’s picks**.

- **Content language** follows your profile and changes TMDB titles and descriptions where available.
- **Vesper’s own menus** follow the TV’s language: English, Dutch, French, German, Italian, Spanish, Portuguese (Brazil) or Polish. If a translation reads wrong, [say so](https://github.com/KC900/vesper-home/issues).
- **Spotlight & feeds → Content region** is shared by the TV. It shapes local releases and service catalogues. **New at home** highlights films recently released to stream, rent or buy in your region.

</details>

<details>
<summary><b>Continue watching and For you</b></summary>

**Continue watching** shows progress or time left when an app shares it through Android TV’s Watch Next. Select a card to return to the app it came from. Hold **OK** to hide a title or, with profiles on, move it to someone else or **Show for everyone**.

**For you** uses what you save and watch to put together recommendations on your TV. Hold **OK** on a suggestion and choose **Not interested**. Under **Settings → Spotlight & feeds**, you can mix these picks into Spotlight or turn them off.

**Settings → Apps & Live TV** lets you bring back hidden titles, turn **Fill in from other apps** on or off, and choose under **Apps that fill in** which apps may add their titles.

</details>

<a id="with-vespertv"></a>
<details>
<summary><b>Use Vesper Home with VesperTV</b></summary>

<br>

[VesperTV](https://github.com/NoXqc/VesperTV) is a free, open-source IPTV and media player for Android TV. It’s a separate app by another maker that happens to share the name, and the two work together:

- **Open a title in VesperTV:** hold **OK** on a film or series and choose **Open in VesperTV**, or **Open with…** if you have more players. To use it every time, pick it under **Settings → Apps & Live TV → Player app**. VesperTV opens the title’s page, ready to play. If none of your playlists or add-ons has the title, VesperTV says so.
- **Pick up where you stopped:** with **Continue watching access** and **Fill in from other apps** on, VesperTV can share your progress on Home. Press **OK** to resume. Titles you’ve only saved stay in VesperTV.
- **Live TV:** go to **Settings → Apps & Live TV → Live TV opens → Another app…** and choose VesperTV. The Live TV tile on Home then starts it.

**Opening titles needs VesperTV 1.0.77 or newer.** For now that’s a test build (1.0.77-dev.1331 or newer): in VesperTV’s own settings, open **Backup & devices**, then **Check for Updates**, and set **Update channel** to **Test builds**.

</details>

<details>
<summary><b>Choose a player for just one film</b></summary>

Set your usual player under **Settings → Apps & Live TV → Player app**. For one title, hold **OK** on the play button in Details to open **Open with…** without changing your default.

Nuvio and its forks, including Arc, KE, One and Enhanced, Stremio and [VesperTV](#with-vespertv) can open titles directly. VesperTV and compatible Nuvio and Jellyfin clients can share progress with Continue watching. Stremio can open a title without sharing progress. You can pin Plex or Kodi as apps, but Vesper doesn’t browse their libraries.

</details>

<details>
<summary><b>Evening mode, Ambient and sleep timer</b></summary>

- **At startup**, a star crosses the sky before Home appears. Skip it with **OK** or turn off **Welcome animation** in **Look & feel**.
- **After sunset**, Evening mode warms and dims the artwork. In **Look & feel → Atmosphere**, try Cinema Night or let Live Weather bring rain or snow to Home. Set your city under **Home & ambient → Weather location**.
- **When Home goes quiet**, the controls can fade away. Set **Home & ambient → Ambient mode after**. Just below it, choose whether to show the clock and let **Art-Frame backdrop rotation** change film stills or your own wallpapers every minute. Like a film you see? Press **OK** and its page opens.
- **Over any app,** Ambient can be the TV’s own screensaver: **Settings → Home & ambient → TV screensaver**. A Fire TV with Amazon’s Ambient Experience keeps Amazon’s.
- **Sleep timer** at the bottom of Settings offers 30, 60 or 90 minutes. If Continue watching knows how much is left, you can also choose **After** and the title, with three extra minutes for the credits. For a set time, hold **OK** on the gear on Home and choose **Sleep timer → Choose a time…**. The timer on Home lets you add time or cancel.
- **Bedtime** under **Device & remote** sets the same bedtime every day. On Android 12 and 13 that uses Android's **Alarms & reminders** access: if it's switched off for Vesper, the TV may switch off around ten minutes later, or later still while the TV saves power. An hour before, the timer shows on Home, so you can add time or cancel for tonight. It isn’t a lock: the TV can be turned back on.
- Turning the TV off needs **Vesper Home button** switched on (Android 9 or newer) or Network debugging. On a Fire TV, see [What works on each TV](#what-works-on-each-tv).

</details>

## Apps and TV controls

Keep your sports app beside Live TV and leave the rest in All apps. Depending on your TV, you can also switch HDMI inputs, free up space or block ads and trackers with NextDNS.

<details>
<summary><b>Pin, group or hide your apps</b></summary>

In **All apps**, hold **OK** on your sports, music or VPN app to **Pin to Cinema Dock**. The dock holds up to ten apps. Hold **OK** on a dock icon to move it left or right.

Group apps under Watch, Play, Listen or Tools in All apps. Choose **Change order** to put a group in your own order with the arrows. To bring back an app you hid, choose **Settings → Apps & Live TV → Hidden items**.

</details>

<details>
<summary><b>Quick menu, remote buttons, the Shield remote and HDMI inputs</b></summary>

Hold **OK** on the gear on Home for a quick menu: **Turn off**, **Sleep timer**, **Wi-Fi**, **Sound**, **Recent apps** and the TV’s own settings. It leaves out what your TV can’t do. **Recent apps** shows only on a TV with Android TV’s own recent apps screen, such as the Shield. **Sound** isn’t there on the Shield, nor on a Fire TV with Fire OS 8: an app can’t open their sound pages.

Give a spare button on your remote a job under **Settings → Device & remote → Remote buttons**: an app, **All apps**, **Live TV**, Vesper’s settings, or nothing at all. Home, Back, the arrows, OK, volume, mute and power keep theirs. It uses the **Vesper Home button** service, so switch that on first. On a Fire TV, see [What works on each TV](#what-works-on-each-tv).

On the Shield, enable **Vesper Home button** in Accessibility. Press Home once for Vesper, twice for recent apps or hold it for All apps. The service never reads the screen.

The Shield’s Netflix button can get a job too, and Netflix stays on. Or turn on **Disable Netflix button** under Settings → Device & remote → Remote buttons, which **also disables the Netflix app**. Switch it off to bring the app back.

On TVs that expose HDMI inputs to Android, look for **HDMI** at the top of Home. If the TV reports several ports, you can pick one. Availability and switching depend on the TV. Don’t need it? Hide it with **Home & ambient → HDMI button**.

</details>

<details>
<summary><b>Block ads and trackers with NextDNS</b></summary>

On TVs with **Network debugging**, Vesper can use your NextDNS profile to filter DNS requests across the TV. What gets blocked depends on your profile.

1. Find your profile ID in your NextDNS account. On the phone page, open **Advanced (Live TV & NextDNS)**, enter it under **NextDNS Profile ID** and choose **Save settings**.
2. On the TV, turn on **Settings → Device & remote → Ad & tracker blocking** and confirm. Use the same switch to turn it off.

Wireless debugging alone won’t work for this setting. [Device requirements](docs/features.md#nvidia-shield-controls) · [Privacy](docs/help-and-privacy.md#privacy)

</details>

<details>
<summary><b>Free up storage and find settings</b></summary>

Use **Search settings** at the top of Settings. Say or type a setting’s name and press **OK** to jump to it. The TV’s own settings are one press away at the foot of Settings’ left column.

- Under **Device & remote**, check free space or choose **Biggest apps**. With **Network debugging**, you can clear app caches, change animation speed and, on supported devices, turn off **Google TV recommendations**.
- Finished setting up? Turn on **Hide setup checklist** at the bottom of the checklist. Next time you open Settings it stays out of the menu. Find it again under **Backup & updates → Setup checklist**.

[Device help](docs/help-and-privacy.md#troubleshooting) · [Mac and Windows tools](docs/build-and-tools.md#mac-toolkit)

</details>

<details>
<summary><b>Back up or move to another TV</b></summary>

On the phone page, open **Backup & Restore** and choose **Download backup**. On the other TV, scan its setup code and choose **Restore from file** on your phone.

The file includes profiles, Watchlists, Live TV favourites and avatar photos. Keys and private links are excluded by default. If you include them, set a passphrase to protect them. Wallpapers stay on the original TV.

[What travels with your profile](docs/features.md#profiles-and-backups-optional)

</details>

<a id="updating"></a>
<details>
<summary><b>How do I update or go back?</b></summary>

<br>

- **From v1.6.0 onwards**, with **Check for updates** on, Vesper checks at most once a day. Home offers each new version once. Choose **Install now** (Android asks you to confirm installation), or come back to it in Settings.
- **Manual updates from v1.4.0 onwards:** **Settings → Backup & updates → About & updates → Install now**.
- **On v1.3.3:** **Settings → Device & Live TV → About → Install now**.
- **Earlier versions:** enter **`4975548`** in Downloader. Your settings stay either way.
- **Going back:** on Google TV or Android TV with Google’s launcher, start with **Settings → Device & remote → Uninstall Vesper**. On stock Fire TV or other TVs, see [full update and recovery instructions](docs/help-and-privacy.md#updating-and-going-back).

</details>

<br>

<p align="center">
  <img src="screenshots/v6-ambient-godfather.jpg" alt="In Ambient mode, the controls fade away. The Godfather fills the screen, with the time and weather in the corner." width="100%">
  <br>
  <b>Leave the remote on the sofa.</b><br>
  <sub>With Ambient on, the controls fade and the film stays. On Home, press <b>OK</b> to open its page. Over another app, <b>OK</b> just wakes the TV.</sub>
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
  <sub>Vesper started as a fork of <a href="https://github.com/jyotiprakash101/horizon-home-kit">Horizon Home Kit</a>, and parts of it, such as its themes, are based on <a href="https://github.com/trbrnt/Veil">Veil</a>. This product uses the <a href="https://www.themoviedb.org">TMDB</a> API but is not endorsed or certified by TMDB. Vesper hosts no video: it shows metadata from keys you provide and opens apps already on your TV.</sub>
</p>
