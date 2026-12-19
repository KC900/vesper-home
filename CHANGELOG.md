# Changelog

What changed in each release of **Vesper Home** (`com.vesper.home`).

> [!TIP]
> Every release replaces the APK in the permanent [`latest`](https://github.com/KC900/vesper-home/releases/tag/latest) release, so Downloader code **`4975548`** always installs the newest version. Your settings stay.

| Version | Date | In short |
|---|---|---|
| [v1.8.2](#v182) | 20 Dec 2026 | All shelves together again, if you prefer; Bedtime on time on Android 12 and 13 |
| [v1.8.1](#v181) | 19 Dec 2026 | The sleep timer works again on Android 12 and 13; Down from Continue watching at Compact size |
| [v1.8.0](#v180) | 18 Dec 2026 | One shelf at a time, with more room for the film; the Home button on Android 13 and newer without a computer; Interface size: Compact, Normal or Large; a Finish for every button and panel: Frost, Crystal or Basalt; your own order in All apps; a quick menu behind the gear; turning the TV off at a set time; a Spotlight from your own lists; sharper Continue watching pictures; works together with VesperTV; Settings in six clearer pages |
| [v1.7.2](#v172) | 16 Dec 2026 | The Home button stays on when you update, on Android 13 and later |
| [v1.7.1](#v171) | 16 Dec 2026 | OK in Ambient opens the film you see, a message when no player app is installed, the screensaver in the setup checklist |
| [v1.7.0](#v170) | 15 Dec 2026 | Seven more languages, Ambient as the TV's own screensaver, remote buttons with a job, Live TV opening the app you choose, a 10-app dock |
| [v1.6.1](#v161) | 13 Dec 2026 | Your place on the shelf kept while Home refreshes, the spotlight speed you picked kept after dark, a setup checklist you can hide, apps installed from another app ready to pin |
| [v1.6.0](#v160) | 12 Dec 2026 | A starry welcome when the TV turns on, an update notice on Home, Search settings, a gliding focus ring and Reduced motion, New at home, More from a collection, passphrase-locked backups, add-on health, faster pictures, a safety net if Home keeps stopping |
| [v1.5.1](#v151) | 11 Dec 2026 | Google TV home screen fixes, an HDMI input picker, Continue watching access, Polish |
| [v1.5.0](#v150) | 11 Dec 2026 | Stremio-compatible add-ons in Live TV and on the Watchlist shelf, your own wallpapers, icon packs, hide Live TV, an 8-app dock, India's languages, lighter on Fire TV Sticks |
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

## v1.8.2

*20 December 2026*

**In short:** the dock stays as calm as ever. If you'd rather see every shelf at once, one switch brings them back. And on Android 12 and 13, Bedtime can now turn the TV off on the minute.

### All shelves together, if you prefer

Turn off **Settings → Home & ambient → One shelf at a time**, and **Down** from the dock brings up Continue watching, your Watchlist or For you, and your streaming services together, as in 1.7.2. The film's title gets smaller to make room. **One shelf at a time** stays on unless you turn it off, and Classic doesn't change. After the update, Home's **What's new** card says where the switch is, once.

### Fixed in 1.8.2

- **A shelf could slide past its first card:** pressing **Right**, **Back** and **Down** in quick succession opened the shelf on its first card while the row kept sliding, so the card you were on ended up off screen. Found in testing; nobody reported it. It could happen on every TV with Reduced motion off.
- **Bedtime and the sleep timer on Android 12 and 13:** the TV switched off about ten minutes after the time you set. Seen on a Hisense TV with Android 12 ([#8](https://github.com/KC900/vesper-home/issues/8)). Vesper now asks Android for **Alarms & reminders**, which Android 12 and 13 normally give without asking you, and with it the TV goes off on the minute. If it's switched off for Vesper, the TV may switch off around ten minutes late again, or later still while the TV saves power.

### Licence

From this release on, Vesper Home is licensed under GPL-3.0 ([#15](https://github.com/KC900/vesper-home/issues/15)). Parts of it, such as its themes, are based on [Veil](https://github.com/trbrnt/Veil) by trbrnt, which is GPL-3.0 too, by way of Horizon Home Kit. The notices are in [`NOTICE`](NOTICE). Nothing changes in how you use Vesper.

**Earlier versions:** 1.0.0 to 1.8.1 went out labelled MIT, but they hold the same parts based on Veil, so they're GPL-3.0 as well. Their source stays on GitHub: the [tags](https://github.com/KC900/vesper-home/tags) v1.3.3 to v1.8.1, and for the versions before, the commit named after each: [1.0.0](https://github.com/KC900/vesper-home/tree/594190b6e6660c249836d767b53ef94f671299b3) · [1.1.0](https://github.com/KC900/vesper-home/tree/a6dd7ad2408423a81d106187901ea28c80cd4886) · [1.1.1](https://github.com/KC900/vesper-home/tree/fdfce90eb6d0cfa702eba1d31cb3b0b11512b311) · [1.1.2](https://github.com/KC900/vesper-home/tree/cc2e21a016e038121faf7186373965ddd409cb1f) · [1.1.3](https://github.com/KC900/vesper-home/tree/23f3be0c3b05f0ad41b784764b8a0ac758350a7c) · [1.2.0](https://github.com/KC900/vesper-home/tree/722865f7e154dce94195818bdcaf410a7d47060b) · [1.2.1](https://github.com/KC900/vesper-home/tree/195a88c34c7e5de4c95e059f9e58590b6bc9f811) · [1.3.0](https://github.com/KC900/vesper-home/tree/fc20d29d993006f3c2158d58eb7660e744a67ade) · [1.3.1](https://github.com/KC900/vesper-home/tree/319afd106e9b9b7ebe023195779546ec8567d330) · [1.3.2](https://github.com/KC900/vesper-home/tree/5d4114ea956958fcfe4fe023c30b94e1d7c2aabc).

### What changes on each TV

- **Every TV:** the switch sits under **Cinema Dock layout**. It's hidden in Classic, and your choice stays when you switch layouts. At **Large** size with **Extra large** margins, the title gets smaller still while all shelves are open.
- **Android 12 and 13** (many Google TV and Android TV sets): with **Alarms & reminders**, Bedtime and the sleep timer switch the TV off on the minute. The first timer right after updating may still come around ten minutes late.
- **Android 14 and newer, and Android 11 or older, such as the Shield:** the sleep timer doesn't change.

The switch and the slide fix were tried on an NVIDIA Shield, a Fire TV Stick 4K and a Chromecast with Google TV, and the switch in the Android TV emulator at every size. Bedtime on Android 12 and 13 only in checks on a computer: none of those TVs runs Android 12 or 13.

---

## v1.8.1

*19 December 2026*

**In short:** the sleep timer works again on Android 12 and 13, and **Down** lands on the card you're looking at.

### Fixed in 1.8.1

- **Sleep timer on Android 12 and 13:** choosing a timer closed Vesper and brought you back to Home, as if it had restarted. Bedtime could do the same in its last hour. Seen on a Hisense TV with Android 12 ([#8](https://github.com/KC900/vesper-home/issues/8)). It works again with **Vesper Home button** or working Network debugging. The timer stays on Home until the TV goes off, so you can still add time or cancel, and switching **Bedtime** off stops it.
- **Down from Continue watching at Compact size:** in Classic, **Down** landed on the second card of the row below. It now lands on the card under the one you're on ([#14](https://github.com/KC900/vesper-home/issues/14)). Normal and Large, and the Cinema Dock, work as before.

### What changes on each TV

- **Android 12 and 13** (many Google TV and Android TV sets): the sleep timer and Bedtime work again, but Android lets Vesper turn the TV off only within about ten minutes after the time you set, not on the minute. The one-minute notice can come late too, or not at all.
- **Android 14 and newer, and Android 11 or older, such as the Shield:** the sleep timer was fine there and doesn't change.
- **Fire TV:** nothing changes. Turning the TV off from Vesper still isn't possible from the TV's own settings.

Tried in the Android TV 14 emulator, and in checks on a computer that copy how Android 12 and 13 refuse the timer. Not tried on a real TV with Android 12 or 13.

---

## v1.8.0

*18 December 2026*

**In short:** more room for the film. Press **Down** and one shelf comes up, with the picture above it. Pick a size that suits your sofa, choose what Vesper's buttons are made of, and let the TV switch itself off at bedtime.

- **Interface size:** **Settings › Home & ambient › Interface size** has Compact, Normal and Large. A shelf shows 8, 7 or 6 whole cards, and every screen follows: Home, Details, Search, Settings, Live TV, All apps and Ambient. The film's title and the margins along the screen don't grow, so the picture stays in view. Large needs the Cinema Dock: in the Classic layout four rows would leave no room for the title. Asked for on Reddit and in [#11](https://github.com/KC900/vesper-home/issues/11).
- **Finish:** under **Settings › Look & feel › Finish**, choose what Vesper's buttons and panels are made of, on every screen: the clock, the dock, menus, Details, Search, Settings and All apps. Each profile has its own choice, and it works with every theme.
  - **Frost** is the dark glass you know. It's the default, so nothing changes until you choose.
  - **Crystal** is clear glass: the film shows through, and the edges bend it a little. It darkens itself over a bright picture, so text stays readable. On Android 8 and 9, which includes many Fire TV Sticks, the edges shine but don't bend the picture.
  - **Basalt** is dark, matte stone. Nothing shines through, so it's the calmest to read.
- **One shelf at a time:** with the Cinema Dock, press **Down** and you see one shelf at the bottom of the screen, with the film's title at full size above it. Before, Continue watching, your Watchlist and the streaming services were on screen together and the film was squeezed in above them. **Down** goes to the next shelf and **Up** to the one before; from the first shelf, **Up** goes back to the dock. **Back** always does. A small line under the shelf names the next one. Each shelf keeps your place until you're back on the dock. The Classic layout still shows all its rows.
- **The Home button without a computer:** on Android 13 and newer, such as a Chromecast with Google TV, Android locks Vesper's Home button, and until now only a computer could unlock it. Now your phone can. Choose **With your phone** in the setup checklist, follow four steps on the phone page and type the six digits your TV shows. Vesper does the rest and switches Wireless debugging off again. The steps are in the [guide](docs/help-and-privacy.md#unlock-the-home-button-with-your-phone).
  - **Tried on:** a Chromecast with Google TV (Android 14) and Google's Android TV 14 emulator. Other brands and Android versions haven't been tried yet.
  - **Needs:** a TV that offers Wireless debugging, and Wi-Fi on it, also when it has a network cable.
  - **Not on a Fire TV:** Amazon keeps the Home button there.
- **Your own order in All apps:** hold **OK** on an app, choose **Change order**, move it with the arrows and press **OK** to drop it. An app stays in its group (Watch, Play, Listen, Tools); **Move to** still takes it to another. Groups you don't touch stay A to Z. In a group you changed, newly installed apps come last. The order is the same for every profile and part of your backup. Asked for on Reddit.
- **A quick menu behind the gear:** hold **OK** on the gear on Home for **Turn off**, **Sleep timer**, **Wi-Fi**, **Sound**, **Recent apps** and the TV's own settings. Only what your TV can do is in it: for Turn off and the timer, see **Turning the TV off on each TV** below. Recent apps needs Vesper Home button and a TV with Android TV's own recent apps screen, such as the Shield. Wi-Fi and Sound open the TV's own pages: an app can't switch them itself. Sound isn't there on the Shield, nor on a Fire TV with Fire OS 8: an app can't open their sound pages. Asked for on Reddit.
- **Turn the TV off at a set time:** once, or every day. For tonight, hold **OK** on the gear on Home and choose **Sleep timer › Choose a time…**: a list of half hours, up to twelve hours ahead. For every day, pick a time under **Settings › Device & remote › Bedtime**. From an hour before, Home shows the time with a moon; press **OK** on it to add time or cancel for tonight. A timer you set yourself goes first. It isn't a lock: whoever turns the TV back on can keep watching. Asked for in [#8](https://github.com/KC900/vesper-home/issues/8).
- **Turning the TV off on each TV** (Turn off, the sleep timer and Bedtime):
  - **Shield and other Android TV:** with **Vesper Home button** switched on (Android 9 or newer), or with Network debugging.
  - **Google TV:** with **Vesper Home button** switched on. Google TV on Android 13 or newer has no Network debugging.
  - **Fire TV:** not from the TV's own settings. They don't list Vesper's service, and Network debugging there doesn't help. A computer can switch the service on (Fire OS 7 or newer): see [What works on each TV](README.md#what-works-on-each-tv).
- **Spotlight from your own lists:** under **Settings › Spotlight & feeds › Titles from**, fill Home's Spotlight with **Continue watching**, your **Watchlist** or one film or series list from your add-ons, instead of Vesper's picks. Your list shows as it is, in its own order, and Ambient shows the same titles. Titles you're watching come with the episode and how far you are. While your list is empty, Vesper's picks show. Each profile has its own choice. Continue watching can only show apps that share it with the TV: Nuvio does, Stremio doesn't. Asked for in [#4](https://github.com/KC900/vesper-home/issues/4) and on Reddit.
- **Sharper pictures behind Continue watching:** select a title from Nuvio and Home now shows TMDB's large picture full screen. Before, it could be a small episode picture or a poster blown up to fill the screen. Ambient, the Spotlight and titles you save to your Watchlist from there use it too. The card keeps Nuvio's own picture. It needs your TMDB key. Titles from other apps keep the picture their app gives, because Vesper can only find those by name. Asked for on Reddit.
- **Vesper Home and VesperTV:** [VesperTV](https://github.com/NoXqc/VesperTV), a free IPTV and media player by another maker that happens to share the name, now works together with Vesper Home. The [guide](README.md#with-vespertv) has the steps.
  - **Open a title there:** hold **OK** on a title on Home or on a streaming service's page and choose **Open in VesperTV**, or **Open with…** if you have more players. In Details, hold **OK** on the play button. To use it every time, pick it under **Settings › Apps & Live TV › Player app**. It opens the title's page; nothing plays by itself. On Auto, Nuvio still comes first, then Stremio.
  - **Continue watching:** what you're watching in VesperTV comes up on Home, and **OK** takes you back to it. VesperTV's own watch list stays in VesperTV.
  - **Live TV:** the Live TV tile can start VesperTV: **Settings › Apps & Live TV › Live TV opens › Another app…**.
  - **Needs:** VesperTV 1.0.77 or newer to open titles; at the moment a test build, 1.0.77-dev.1331 or newer. VesperTV can only show a title one of your playlists or add-ons there has; if none does, it says so.
  - Thanks to its maker, who asked for this and added the link, in [#9](https://github.com/KC900/vesper-home/issues/9).
- **Settings in six pages:** the left column now fits on one screen, with **Profiles** on top. A setting with several choices opens a list, and **Left** always brings you back to the pages. With more than one profile, a small name tag marks the settings that are yours alone. Your settings stay as they are. What moved:
  - **Look & feel:** colours from artwork, Evening mode, the icon pack and the welcome animation joined themes and backdrops.
  - **Home & ambient:** the dock, Interface size, the clock, the weather, and everything about Ambient and the screensaver.
  - **Spotlight & feeds:** content region and add-ons joined the spotlight and For you.
  - **Apps & Live TV:** your player, Continue watching and Live TV on one page. **Hidden items** brings back anything you hid.
  - **Device & remote:** the Home button and the default home app are under **Home screen & button**, the Shield's Netflix switch under **Remote buttons**, and app sizes under **Biggest apps**.
  - **Backup & updates:** phone setup, the TMDB key and the setup checklist.

**Fixed**

- **Sleep timer on Android 12 and newer:** the TV could go off much later than the time you set: a 30-minute timer up to 22 minutes late. It's on time now while Vesper runs. If the TV has closed Vesper, Android may put it off for a while.
- **Sleep timer and a TV you had already switched off:** on Android 12 and newer, a timer could wait in deep sleep until you switched the TV on again, and then turn it off. A timer that's more than fifteen minutes late now does nothing.
- **Sleep timer without Network debugging:** it ended in a message instead of turning the TV off. With Vesper Home button switched on it now works without debugging.
- **Sleep timer on a TV that can't be turned off yet:** Settings set the timer without a word, and you only heard that it couldn't work when the time was up. It now says so right away, with what to switch on.
- **Sleep timer when the TV's clock is put right:** 30 minutes could become much shorter or longer if the clock jumped while the timer ran, for example just after the TV started. The length you chose now stays the same. A set time and **Bedtime** follow the TV's clock, also when it goes back a few hours.
- **Sleep timer changed at the last second:** the old timer could still turn the TV off. Only the timer you see counts now.
- **The menu on a streaming service's page:** hold **OK** on a title there and press **Down**, and the highlight left the menu after a step or two, so you couldn't reach the choices below. Now it stays in the menu.
- **The wrong title from an add-on:** when TMDB doesn't know a title's IMDb ID, Vesper Home looks it up by name and can find another film with the same name. Opening **Details** could then give your title that film's ID. Nuvio, VesperTV and your Watchlist now only get the title's own ID.
- **Saved titles in Continue watching:** some apps, VesperTV among them, also tell the TV what's on your watch list there. Home showed those as Continue watching, with "Because you watched" for a film you hadn't started, and they could push what you were really watching off the row. Titles you only saved now stay out.
- **An episode that opened as a film:** when an app shared an episode without its season and episode number, as VesperTV does for a playlist, **Details** could show a film with the same name. Now it looks for the series.
- **"Nuvio isn't installed" when you use another player:** with VesperTV or Stremio and no TMDB key, some streaming services on Home (AMC+, for example) said Nuvio was missing. What they need is your TMDB key, and that's what it says now. In the Classic layout, Home also said "Streaming on Nuvio" above every service; now it names your player.
- **Back from the TV's own settings:** open Wi-Fi or another of the TV's settings pages from Vesper Home, and **Back** could take you to a settings page you had left open earlier. Now it brings you back to Vesper Home.
- **Back from a Fire TV's settings:** open **System settings** from Vesper Home on a Fire TV, and **Back** took you to Amazon's home screen. Now it brings you back to Vesper Home.
- **One colour in Settings:** if the film on Home changed while Settings opened, the switches could get the new film's colour while the headings kept the old one.
- **The Cinema Dock order box in All apps:** with eight or more apps in the dock, or long names, the apps ran past both edges of the box. Now they stay inside it and slide under its edge as you move along. Thanks to the photo in [#13](https://github.com/KC900/vesper-home/issues/13).
- **Back on Home in the Classic layout:** without a TMDB key, **Back** could do nothing, and after closing What's new the highlight jumped to the top right corner. Home now always finds its first card again.
- **The year on a Watchlist card:** with a longer title it was cut in half, as in "Dune: Part Two · 20…". Now the year is left out when it doesn't fit.
- **Search and a person's page:** the last poster in a row faded out, then came back as a hard strip at the edge of the panel. Posters now slide under the edge.

---

## v1.7.2

*16 December 2026*

**In short:** on a TV with Android 13 or later, updating Vesper no longer switches the Home button off.

### Fixed in 1.7.2

- **The Home button stays on when you update.** On Android 13 and later, **Install now** made Android switch **Vesper Home button** off and lock it. Home then opened the TV's own home screen and **Remote buttons** stopped, until you switched it on again from a computer. Vesper now hands the update to Android another way, with the same question on screen. Thanks to the tip in [#9](https://github.com/KC900/vesper-home/issues/9).
- **One last time:** updating *to* 1.7.2 can still switch it off, because the version already on your TV does the installing. [Unlock it once, then switch it back on](docs/help-and-privacy.md#troubleshooting). Later updates leave it on.
- **Older Android:** TVs with Android 12 or earlier, such as the Shield, don't have this lock and update as before.

---

## v1.7.1

*16 December 2026*

**In short:** when Ambient shows a film you'd like to see, press OK and its page opens. Vesper says so when a title needs Nuvio or Stremio, and the setup checklist now offers Ambient as the TV's screensaver.

- **OK in Ambient opens the film you see:** its page opens over Home, and Back returns to Home. Volume and mute leave Ambient on; any other button brings Home back, as before. It also works in the TV's screensaver (**Vesper Ambient**) when that started over Vesper's Home; over another app, OK only wakes the TV. Your own wallpapers have no page to open.
- **The screensaver in the setup checklist:** **TV screensaver** is now also under **Customize** there, so a new TV's owner finds Ambient. The checklist keeps its four steps. A Fire TV that always shows Amazon's Ambient Experience doesn't get the row, since Vesper can't change that.
- **No What's new card:** 1.7.0's notes stay.

### Fixed in 1.7.1

- **Open says why nothing plays.** On a TV without Nuvio or Stremio, **Open** did nothing and said nothing. It now tells you to install one of them first. It also shows a message when the player you picked is gone or won't start. Asked about on Reddit.
- **Ambient names the film it shows.** When you were on a shelf card, a streaming service or your own wallpapers, Ambient's first minute showed the spotlight's name under the wrong picture. The name, and the page OK opens, now always belong to the picture you see.
- **Holding a button to leave Ambient** only brings Home back. Before, it could also move the selection.
- **The ring around your card is there when you come back.** After a streaming service's page or the TV's screensaver, the card was still selected on Home but its ring was gone until you moved.
- **Add-on lists on Home keep up.** New titles from an add-on could take hours to appear, and **Reload now** didn't bring them. Home now asks about every 30 minutes while it's open, and **Reload now** fetches the titles too. ([#12](https://github.com/KC900/vesper-home/issues/12))
- **A new Spotlight batch brings other titles.** Some came straight back in the next batch. It now first uses titles that weren't in the last one, so you only see one twice in a row when there aren't enough others. With few titles from your own country, some batches have fewer of those. **New titles every** also says when that is: every 6 hours means at 0:00, 6:00, 12:00 and 18:00. ([#12](https://github.com/KC900/vesper-home/issues/12))
- **Dutch:** a spotlight title from your own country now says *Uit België* instead of *Herkomst: België*.

---

## v1.7.0

*15 December 2026*

**In short:** Vesper speaks seven more languages: Dutch, French, German, Italian, Spanish, Portuguese (Brazil) and Polish. Its Ambient can be the TV's own screensaver, so it also shows over other apps and on a TV where Vesper isn't the home screen. Spare buttons on the remote can get a job. Live TV can open the app you watch TV in, the dock holds 10 apps, and you choose which apps fill in Continue watching.

### Screensaver
- **Ambient as the TV's screensaver:** **Settings → Device & storage → TV screensaver**. Android then starts Vesper's Ambient when the TV has been idle, whatever app is open: your own wallpapers when Home shows those, otherwise the spotlight's titles, a new picture every minute, with the clock and the title's name. Any button ends it. It follows the two Ambient switches in **Layout & weather**: with *Art-Frame backdrop rotation* off it's a clock that travels over black, which is the kindest to an OLED panel.
- **Handing it over and back:** on a TV whose own screensaver settings list other screensavers (Android TV does), pick **Vesper Ambient** there. Where they don't (Google TV), **Use Vesper's Ambient** changes Android's setting through network debugging, like the Home screen tweaks, and **Give it back to the TV's own** restores the screensaver the TV had (switched off again, if it was off). From a computer it's one line: `adb shell settings put secure screensaver_components com.vesper.home/.AmbientDream`.
- **Fire TV:** with Amazon's Ambient Experience, a Fire TV shows Amazon's screensaver whatever is set, so the row reads **Fire TV's own** and says why. Over Vesper's Home, Vesper's Ambient still comes on by itself (**Ambient mode after**).
- **Home's own sources:** the titles and pictures come from the spotlight, through the TMDB key you already have, reusing what Home saved when it can (no new service or address). Without a key it shows your wallpapers, or the clock alone.

### Your language
- **Vesper in seven more languages:** Dutch, French, German, Italian, Spanish, Portuguese (Brazil) and Polish. Vesper follows the TV's language: set the TV to one of them and Home, Settings, the TV guide and every message follow, with the TV's own menu names where Vesper points you to them. A TV in Portugal's Portuguese gets Brazil's; any other language stays English. Titles and descriptions still come in your **Content language**.
- **How they were made:** translated with AI, checked by two independent AI reviews, and looked at on a TV in every language. If something reads wrong in yours, say so in a [GitHub issue](https://github.com/KC900/vesper-home/issues).

### Remote
- **Remote buttons:** **Settings → Device & storage → Remote buttons**. *Add a button*, press it on the remote, and choose its job: open an app, **All apps**, **Live TV**, **Vesper settings**, **Vesper Home**, or nothing (to switch off a button you keep hitting). The job works whatever app is open; while the TV sleeps, the button does what it always did. Up to 12 buttons; the list is for the whole TV and travels in a backup.
- **What can't be changed:** Home, Back, the arrows, OK, volume, mute and power always keep their job, so a mistake can't lock you out of the TV. A button the TV wires straight to an app may show that app for a moment first. On a Shield the Netflix button can get a job too, and the Netflix app itself stays on.
- **It needs the Home button service:** that service is what sees the remote. It acts only on Home and on the buttons you gave a job; every other press passes untouched, and it still can't read the screen.
- **On a Fire TV, not yet:** Fire TV's Accessibility settings don't list Vesper's Home button service (seen on Fire OS 8), so it can't be switched on through the TV's settings, and Remote buttons stay off; Settings and its setup checklist say so, and What's new doesn't offer it there. The Home button always opens Amazon's home screen there: Amazon takes it before any app sees it, so Vesper can't change that.
- **The TV's own settings, one press away:** a row at the foot of Settings' left column, named as the TV names them (*Shield settings* on a Shield). Holding OK on Home's gear opens them too.
- **HDMI button:** on a TV with HDMI inputs, **Layout & weather → HDMI button** hides it from Home's top bar.

### Home and Live TV
*Asked for on Reddit.*
- **Live TV opens the app you choose:** **Settings → Live TV → Live TV opens**. Vesper's TV guide, as before, or another app with its own guide, such as Nuvio or an IPTV app. OK on Live TV then opens that app, and so does a remote button set to **Live TV**; Home leaves out the muted preview and *On now* of Vesper's own channels. Uninstall the app and Live TV opens Vesper's guide again.
- **Settings over a calm Home:** while Settings is open over Home, Home's picture behind the panel is softly blurred and dimmed, so the panel is the one thing in front instead of a second Home showing at its edges. On **Look & theme**, which previews your changes live, Home shows through clearly again after a moment.
- **Room for 10 apps in the Cinema Dock** (8 before), next to Live TV and All apps. In the Classic layout the apps row scrolls.
- **Choose which apps fill in Continue watching:** **Settings → Apps & sources → Apps that fill in**. With *Fill in from other apps* on, untick an app to keep its titles out: some apps share suggestions you never started. The list shows the apps whose titles Continue watching would show now; an app you untick stays in it, so you can tick it again later.

### Fixed in 1.7.0

What 1.7.0 fixes. If you reported one of these, this is the update to get.

- **A Settings change that can't work on a Fire TV now says so plainly,** instead of asking to turn on network debugging that's already on (Fire TV).
- **The Home screen row reads Fire TV,** not Google TV (Fire TV).
- **Uninstall Vesper opens Android's uninstall screen,** instead of stopping at a Google home screen the TV doesn't have (Fire TV).
- **Live TV tries every link of a channel.** When a channel's first link connected but sent no picture, the guide said the channel wasn't working about 20 s later, without really trying its other links: each failed at once while the first one was still letting go of the picture (Shield).
- **Search settings** names the TV's own settings as the screen does (*Shield settings*, not *System settings*, on a Shield) and finds them by *Shield*, *TV settings* or *Android settings*. *Netflix* also finds **Remote buttons**.
- **NVIDIA's Input Viewer is under Tools** in All apps, not first under Watch (Shield).
- **On a title's page, Close no longer shifts** when *+ Watchlist* turns into *✓ Saved*.
- **Continue watching keeps the order you watched in.** Anime and animated titles no longer drop to the end of the row (past the 12 cards Home shows) or carry a *Kids* badge: TMDB files much of them under Kids. Reported on Google TV ([#7](https://github.com/KC900/vesper-home/issues/7)).

### Asked for in 1.7.0

- **Vesper in your language:** Polish ([#2](https://github.com/KC900/vesper-home/issues/2)), Spanish ([#3](https://github.com/KC900/vesper-home/issues/3)) and Portuguese (Brazil) ([#6](https://github.com/KC900/vesper-home/issues/6)), with Dutch, French, German and Italian, as described under **Your language** above.
- **Live TV opens the app you choose,** asked for on Reddit, described under **Home and Live TV** above.

---

## v1.6.1

*13 December 2026*

**In short:** come back from a film and keep your place on the shelf as Home refreshes. The spotlight keeps the speed you picked, and the setup checklist can step aside.

- **Your place on the shelf:** Home refreshes its rows when you come back to it. Before, a row could be rebuilt under the card you were on, and the selection jumped to Search, sometimes several times in the first seconds; Fire TV announces app changes in bursts, and each one redrew Home. Now every shelf keeps your place while it refreshes: the same card, or the one that took its place, with the row's scroll as it was. After a refresh, Up and Down wait briefly for the cards to settle. Once you move, Home's own start-up work leaves your focus alone. A burst of app changes is handled once it settles, and Home redraws only when something you'd see has changed. Thanks to the Fire TV Stick 4K Max owner who reported it.
- **The spotlight keeps time:** a speed you pick in **Spotlight & For you → Change title every** now holds day and night. Evening mode used to stretch every title to at least 20 seconds after sunset. If you never picked a speed, the spotlight still slows from 12 s to 20 s in Evening mode. Home's background refreshes no longer restart the countdown either, so a title moves on when it should.
- **Hide the setup checklist:** a new **Hide setup checklist** switch at the bottom of the checklist, off by default. Turn it on, and the next time you open Settings the checklist is gone from the menu, and Settings no longer opens on it, however many steps are done. It's always in **Apps & sources → Setup checklist**, and Search settings still finds it. The choice belongs to this TV: every profile shares it, and backups leave it out. Thanks to the GitHub user who asked for it.
- **Apps you install from another app:** an app installed while Home was away can now be pinned without restarting Vesper. Before, Home only learned about it after a restart, so pinning it seemed to do nothing. All apps and a search that's open follow along too, also when you uninstall an app from its App info. With **Player app** on Auto, Vesper picks its player again when you're back. If a different Nuvio app takes priority, Open and Continue watching follow it. An app removed in the meantime no longer leaves its tile behind.
- **The welcome:** a button pressed just as the welcome appears now only skips it. Before, it could also move the selection on Home behind it. Volume and mute still work while it plays. If you leave Home while the update notice is fading in, the notice waits until you're back, and isn't counted as seen until you've seen it.
- **Update dot:** when **Install now** found nothing newer, the dot on **Backup & updates** in Settings' menu stayed. It now goes as soon as the answer comes in.
- **No What's new card:** 1.6.0's notes stay.

### Fixed in 1.6.1

What 1.6.1 fixes. If you reported one of these, this is the update to get.

- **The selection stays put when Home refreshes**, right after you open Vesper or come back from a film, instead of jumping to Search. Reported on a Fire TV Stick 4K Max, on 1.5.1 and 1.6.0.
- **The spotlight keeps the speed you picked after dark**, also with Evening mode on.
- **The spotlight moves on when it should**, instead of sometimes staying on one title too long.
- **An app installed from another app can be pinned right away**, without restarting Vesper. Search and All apps show it too. Seen on a Chromecast with Google TV.
- **An uninstalled app no longer leaves its tile behind.**
- **Player app on Auto notices Nuvio apps you install or remove.**
- **A button pressed as the welcome appears only skips the welcome.**
- **The update notice counts as seen only once you've seen it.**
- **The update dot goes** when **Install now** finds nothing newer. Seen on a Chromecast with Google TV.

### Asked for in 1.6.1

- **Hide the setup checklist** ([#5](https://github.com/KC900/vesper-home/issues/5)): the new **Hide setup checklist** switch described above.

---

## v1.6.0

*12 December 2026*

**In short:** polish, clarity and faster browsing. A starry welcome when the TV turns on, a notice on Home when a new version is out, Search settings, one gliding focus ring with a Reduced motion switch, *New at home* in the spotlight and one date note in Details, *More from* a film's collection, an optional passphrase for a backup's secrets, add-on health in Settings, pictures that load the ones on screen first, and a plain fallback screen if Home ever keeps stopping. No new shelves, badges or buttons on Home, no new services: everything comes from Android, your TV, or the TMDB key you already have.

### Welcome
- **A welcome when the TV turns on:** when the TV starts or wakes on Home, a night sky builds up for about three seconds: Vesper's evening star with its rings, the Vesper Home name, and small constellations in eight colours. A shooting star goes by, and after about five seconds in all it fades into Home by itself: there's nothing to press. Any button except volume skips it at once, and that press goes no further than the welcome. It plays when the TV wakes on Home, or on the first Home in the two minutes after the box starts; not when you come back from an app later, and not again within two minutes, and with Reduced motion it only fades in and out. A TV that takes long to show a picture after the box wakes may show Home straight away. *Who's watching?* and *What's new* come after it. To turn it off: **Settings → Layout & weather → Welcome animation**.
- **A new version, said on Home:** when Vesper's daily update check (the same GitHub check as before) finds a new version, Home says so: **Install now** opens **Settings → Backup & updates → About & updates** and starts the one-click update there, **Later** (where the focus starts) leaves the dot on the Settings button. It waits until nothing else is open on Home and the remote has been still for a few seconds, and an OK pressed before the notice is fully there does nothing, so an OK meant for a card doesn't land on Install now. Each version is offered once per TV (restoring a backup doesn't change that), only full releases are offered, never test builds, and it's never shown with **Check for updates** off. Install now asks GitHub again first and never installs a version that isn't newer.

### Home
- **A gliding focus ring:** on Continue watching, the Watchlist / For you shelf and the streaming services, one ring glides from card to card, and the focused card zooms a little less than before. Focus moves at once: holding a direction or pressing quickly skips the glide, and a row that refreshes under the ring doesn't make it blink.
- **Up and Down go straight:** from a shelf card, Up and Down land on the card above or below the one you're on, in the Cinema Dock and the Classic layout, instead of wherever Android's search ended up after a row scrolled.
- **Focus stays on the same card:** when the streaming services or the Classic apps row are redrawn (a service pinned or hidden, an app moved), focus stays with the same tile. Continue watching and the Watchlist shelf already did.
- **Reduced motion:** **Settings → Look & theme → Reduced motion**, per profile (and in backups). Focus and pictures change in place: the ring jumps, shelf cards don't zoom, rows scroll at once, the shelves fade in and out without sliding, focus fades are instant, the end-of-row nudge is off and the backdrop stops drifting.
- **Readable over bright art:** Vesper measures how bright the backdrop is behind the title and behind the clock (a tiny copy, on the picture thread). Only where it is bright does a soft extra shade fade in, so dark art looks exactly as before. The shade behind the title fades out softly at its top and right instead of ending in a straight line across the picture. For film art and your own wallpapers; off in Ambient.
- **New at home:** the spotlight's new films are your content region's digital releases (to stream, rent or buy) of the last 45 days, by the region's own dates, labelled *New at home*. A region with too few of them also gets its newest films, as before.
- **Ambient waits for an open page:** Ambient mode no longer starts behind Details, search, the profile picker, a menu or What's new while it's open (or behind Vesper's settings): it starts once you're back on Home and it's been idle long enough.
- **No blank app tiles:** an app whose TV banner is only a colour, with no name or picture in it (seen on a Fire TV), now gets a tile with its icon and name in All apps.
- **A new search starts at its first result:** each row of results begins at its first card, instead of where the previous search's row had been scrolled to (its first card half under the row's fade).

### Details
- **One date note:** the line under the title gets one short note from the details Vesper already loads: *At home since 14 Oct*, *In cinemas*, *At home from 3 Jan*, *New episode Sat 12 Dec · S2 E5*, *Starts …* or *Ended*. Only your region's own dates count.
- **More from \<collection\>:** a film that belongs to a collection starts **More like this** with the collection's other films, oldest first; announced ones come last with their year (or *Announced*). Picking one opens it inside Details, and Back returns focus to it. One more TMDB call, only for such films, kept for a day; Details never wait for it, the collection fills in when it arrives.

### Settings
- **Search settings:** at the top of the Settings rail, or the remote's Search key (with voice). Type or say a setting, results update as you type, and OK opens its page with focus on the setting itself. It knows a few everyday words ("wifi", "screensaver", "celsius") and skips question words ("how do I change the clock"). A setting that only shows once another is on (Temperature after Weather) goes to that one and says so. Only Settings' own wording is searched: never a value, a key or a link.
- **Add-on health:** **Settings → Apps & sources → Add-ons** (and **Live TV → TV add-ons**) say how many add-ons had a problem; an add-on's menu says *Working · 5 min ago*, or what went wrong and whether saved lists stood in. It comes from requests Vesper makes anyway (manifest reloads, lists, guide pages, schedules, channel links): nothing is checked in the background, an empty list isn't a problem, and links never show.
- **Settings over Home:** while Settings is open, Home's clock, buttons, spotlight text and shelves step back, so the panel floats over the backdrop and atmosphere alone instead of a second copy of Home showing at its edges. They come back when you close Settings.

### Safety net
- **If Home keeps stopping:** Vesper is your home screen, so a Home that stops every time it starts would leave the TV with nothing to come back to. When Home stops three times within five minutes (restarting the TV starts that count over, but doesn't end the plain screen once it's there), the next start shows a plain screen instead: your apps by name, **Android settings**, **Vesper settings** and **Try Vesper again**. *Try Vesper again* is one try; if Home stops again within five minutes the plain screen comes back. Installing another version of Vesper brings Home back by itself. The plain screen ends with one line for a bug report (Vesper's version, the kind of fault and where in Vesper it happened). That line and the times of the stops are kept in a small file on the TV; nothing is sent anywhere. A freeze is not noticed, only a stop.

### Backup
- **Lock a backup's secrets with a passphrase:** on the phone page, with *Include TMDB key, NextDNS key & private links* ticked, you can add a passphrase (8 characters or more, typed twice). Those secrets are then sealed in the file with AES-256-GCM, its key made from the passphrase with PBKDF2 (310,000 rounds, a random salt). The passphrase travels only inside the request (never in a link), is wiped after use and never logged.
- **Restoring a locked backup:** the phone page asks for the passphrase. The TV checks the locked part together with everything else before it changes anything, so a wrong passphrase or a changed locked part leaves the TV as it was (the ordinary settings in a backup aren't sealed: a valid change to those still restores). A backup without a passphrase works as before, and Vesper 1.5.0 restores a locked backup without its secrets, keeping the TV's own.

### Faster pictures
- **On-screen first:** pictures already on the TV are decoded on their own threads, never stuck behind downloads. The spotlight's backdrop and logo come first, then the cards on screen, then cards further along a row; when a row comes to rest, the cards now on screen move up.
- **Less waste:** Continue watching, the Watchlist and the spotlight asking for the same picture share one request, a card that moved on no longer gets an old picture, and Home or Details letting go drops what they were still waiting for.
- **Backdrops keep their own room:** full-screen pictures get their own share of the same picture memory (24, 32 or 48 MB by TV), so they no longer push posters out.

---

## v1.5.1

*11 December 2026*

**In short:** Google TV's home screen, checked on a Chromecast HD with Google TV (Android 14). **Uninstall Vesper** reaches Android's uninstall screen on Google TV, and **Go back to the Google TV home screen** puts Google TV's own launcher back. Also: the HDMI button asks which input on a TV with more than one, **Continue watching access** no longer does nothing when Android won't ask, and Polish and Poland for Content language and region.

### Google TV
- **Home screen on Google TV:** **Uninstall Vesper** opens Android's uninstall screen on Google TV boxes, and **Go back to the Google TV home screen** puts Google TV's own launcher back. Google TV boxes carry Android TV's launcher as an empty stub, and 1.5.0 took that for Google's home screen: Uninstall stopped at *Turn on Network debugging*, and Go back pointed Home at a screen that doesn't exist.
- **Google TV recommendations:** the switch no longer shows on Google TV, where it's a stub the system keeps off, and going back to Google's home screen no longer switches it on.
- **A computer is needed on Google TV 13 and later (a correction to 1.5.0):** Google TV on Android 13 and later has no Network debugging, only Wireless debugging, so **Settings → Device & storage → Home screen** can't *Make Vesper your home screen* or *Go back* on its own there, whatever 1.5.0 said about the onn. 4K. From a computer, run `adb tcpip 5555` once (it lasts until the TV restarts) and try again, or use the `use-vesper-home` / `use-original-home` scripts. *Network debugging needed* and the Home button's *restricted setting* hint now say so, with Google TV's own menu path; on older Google TV, *Network debugging needed* points to Network or USB debugging under **System → Developer options** instead, with the computer as the fallback. **Uninstall Vesper** doesn't need it.

### Also
- **HDMI input picker:** on a TV with more than one HDMI input, the HDMI button asks which one, in number order (it used to open whichever Android listed first, such as HDMI 4). Inputs you hid in the TV's settings are left out, and a TV with one input still opens it straight away.
- **Continue watching access:** when Android won't ask for the permission any more (after a second *Deny*, or on a TV that never asks), **Settings → Setup checklist → Continue watching access** now offers to open Vesper's **App info**, where you can allow it, instead of doing nothing. On Fire TV, which doesn't share Continue watching with apps, it says so.
- **Polish and Poland:** **Polski** under **Content language** and **Poland** under **Content region** (GitHub issue 2).
- **No What's new card:** 1.5.0's notes stay. A TV updating from 1.4.0 still sees them once.

---

## v1.5.0

*11 December 2026*

**In short:** Stremio-compatible add-ons for Live TV and for the Watchlist shelf, your own wallpapers as the backdrop, Android icon packs, a switch to hide Live TV from Home, room for 8 apps in the dock, India's languages for Content language, trailers on more TVs, and a lighter Home on Fire TV Sticks and other low-memory TVs. All from community requests.

### Stremio-compatible add-ons
- **Add an add-on with your phone:** paste its link (it ends in `manifest.json`) under **Phone setup (QR) → Add-ons**. Up to 6, shared by everyone on the TV. The phone card is called **Add-ons**: links used by Stremio and Nuvio work here without the Stremio app. Vesper reads what the add-on offers and uses what it can show; an add-on that only gives stream links (a torrent add-on, say) is turned away with the reason.
- **TV add-ons in Live TV:** an add-on's channel lists appear under **My add-ons** in the guide’s list picker as **📡 \<name\>**, next to My playlist, with their groups as categories, favourites, zapping and the live preview. When the add-on has a programme guide, the guide shows what's on. Stream links are fetched when you tune in (an add-on's links expire), and are reused for up to 10 minutes.
- **List add-ons on the Watchlist shelf:** pick up to 3 film or series lists from your add-ons under **Settings → Spotlight & For you → Lists from add-ons**. They become more sides of the Watchlist shelf, and its first tile goes round Watchlist, For you and your lists. Each profile picks its own, with up to 30 cards per list. The same picker is under **Settings → Apps & sources → Lists on the Watchlist shelf** and in an add-on’s own menu as **Pick its lists for the Watchlist shelf**. Hold OK on a title for **Details**, **Open**, **Open with…** or **+ Add to Watchlist** (it's looked up on TMDB first, so For you can use it too).
- **Manage them on the TV:** **Settings → Apps & sources → Add-ons** (also under **Live TV → TV add-ons**) lists your add-ons; pick one to reload or remove it.
- **Links stay private:** an add-on link often holds an API key, so like a playlist link it stays in Vesper's private storage, is never logged or shown again, and stays out of a backup unless you tick secrets in. Pictures from an add-on's own servers (rating posters, say) aren't saved with a Watchlist title either, as their links can hold your key. A link to an add-on's settings page (`…/configure?…`) is turned away with a hint to use its **Install** or **Copy link** button instead.
- **Large series catalogs:** lists that include every episode now load; Vesper skips episode lists while reading catalog pages, while keeping them for channel schedules.
- **Public posters stay:** IMDb posters and other supported public-host artwork are kept on Watchlist saves; private artwork links are excluded, and Vesper tries to fill missing pictures from TMDB.
- **The right title in Details:** a title with an IMDb id (as add-on lists give) is looked up on TMDB by that id instead of by its name.

### Home & look
- **Hide Live TV from Home:** switch off **Settings → Live TV → Live TV on Home**, or hold OK on the Live TV tile and choose **Hide from Home**. The TV guide still opens from Settings.
- **Your own wallpapers:** add up to 20 pictures under **Phone setup (QR) → Wallpapers** (your phone crops them to 16:9; the TV saves them again without the photo's location data), then pick **Settings → Look & theme → Backdrop → Your wallpapers**. The backdrop stays on your pictures while you browse (a new one every 30 minutes), the glass takes its colours from them, and Ambient mode's Art-Frame turns through them. Each profile picks its own backdrop; the pictures are shared and aren't part of a backup.
- **What's new:** after an update, Home shows the release's highlights once on a glass card (not after a first install, which goes straight to the setup checklist). **Settings → Backup & updates → What's new** opens it again.
- **Room for 8 apps in the dock:** the Cinema Dock (and Pin to Home in the Classic layout) now holds 8 of your apps instead of 6, next to Live TV and All apps. A dock you never changed still starts with your 6 most-used apps.
- **Classic layout with four rows:** with Continue watching, the Watchlist shelf, Apps and Streaming services all on Home, the spotlight title no longer rides up over the clock. The gaps tighten, the title turns compact (as over the Cinema Dock's open shelves), and if it still doesn't fit it gets a little smaller instead of reaching the clock.
- **Icon packs:** **Settings → Apps & sources → Icon pack** lists the icon pack apps on the TV (the ADW, Nova, GO and Apex format most packs use). Its icons replace your apps' own on Home and in All apps. An icon you uploaded with your phone still comes first, and an app the pack doesn't cover keeps its own. A wide picture from a TV icon pack fills the tile like a banner.

### Lighter on Fire TV Sticks
- **Home lets go of its pictures while you watch:** on a low-memory TV (such as a 1 GB or 1.5 GB Fire TV Stick), or whenever Android says memory is short, Home releases its backdrop and poster pictures once a film or another app is in front, and loads them again from the TV's storage when you come back. Its picture cache is also smaller there (capped at 24 MB instead of 48 MB, and lower when the app heap requires it), to leave more memory for the player. A 2 GB TV keeps up to 32 MB, also limited by the app heap.
- **Atmospheres that go easy on the TV:** on a low-memory TV the atmosphere draws fewer particles about 30 times a second, as it does on a 4K screen. While you move around Home it draws less often, so the rows scroll smoothly, and when the TV can't keep up (a quarter of the frames late) it steps down until Home is back on screen.

### Trailers and languages
- **Watch Trailer on more TVs:** trailers now also open in YouTube for Fire TV, TizenTube Cobalt and every SmartTube version (stable, beta, F-Droid and older names), and an app that only takes YouTube's own links gets one. When no app on the TV can play a trailer, a short message says so instead of nothing happening.
- **India's languages:** **Settings → Spotlight & For you → Content language** adds Hindi, Bengali, Tamil, Telugu, Malayalam, Kannada and Marathi. With the region on India, titles made in India (the spotlight's *From India* titles and the service pages' rows, which then read *Tamil series from India* and so on) come in the language you picked; when it has too few, the others fill in. **Auto** and **English** keep all of India's languages.

### Continue watching, Live TV and Details
- **Films with progress from a tracking service stay in Continue watching:** when Nuvio only knows how far you got as a share (progress synced from a tracking service), the film was taken for one started for under 3 minutes and left out. It now shows, with its bar and *40% watched* instead of a made-up *1m left*. Only Nuvio's own rows are read this way. A short video you've watched part of stays too, instead of counting as one barely started.
- **Next episodes say so:** an episode Nuvio lines up next (not started yet) reads **Play next episode** and *Next episode* on Home instead of *Continue watching*.
- **The right title from Nuvio:** Nuvio's rows name the exact title (its IMDb or TMDB id), so Vesper uses that for Details and the Kids check instead of a search by name, which could pick a namesake.
- **Open in Stremio stays in Stremio:** when the Stremio app picked doesn't take a title's link, Vesper tries another Stremio app, never a Nuvio app (which takes such links only to install add-ons and would just open).
- **Live TV starts on a link that works:** a channel starts on the link that last showed a picture, and a link that failed in the last 3 hours is tried last. Vesper keeps this only while it runs, as a fingerprint of each link without its query, never the link itself.
- **Age ratings in Details:** a title's age rating for your content region (else the US one) sits after its year, as *12+*, *PG-13* or *TV-MA*.

### Fixes
- **Home screen on Google TV:** **Settings → Device & storage → Home screen** works on Google TV boxes such as the onn. 4K. It keeps Google TV's own launcher switched on instead of Android TV's, which Google TV doesn't have, and on Android 13 and later it allows the Home button's *restricted setting* before switching it on. Going back to Google's home screen and **Uninstall Vesper** restore Google TV's launcher too. If Android still refuses, the message says whether the home screen or the Home button didn't take.
- **Home screen on the Shield:** where the TV's own launcher keeps priority for Home, as on the Shield, **Device & storage → Home screen** offers **Go back** while the Home button brings up Vesper, and *Make Vesper your home screen* no longer reports a failure when it worked. **Default home app** and the setup checklist show Vesper once it's the home app.
- **Uninstall Vesper** reaches Android's uninstall screen: Android closed it at once because Vesper didn't declare the permission apps need for it. It also goes there only once Google's home screen is really back, so the TV keeps a working one.
- **Settings remembers its page:** after setup, it starts on **Layout & weather** the first time and then returns to where you left it. The unfinished setup checklist and explicit profile shortcuts still take priority.
- **Back after What’s new:** Settings returns to the row you opened it from. On Home, the same card restores normal focus and atmosphere when dismissed.
- **Long menus:** scrolling rows stay inside their visible area instead of drawing over the title; focus outlines still have room at the sides.
- **Poster-only titles:** add-on titles with an IMDb ID show a proper wide backdrop instead of a blown-up poster. The poster is used only when there's no backdrop, and a missing backdrop isn't requested again on every visit.
- **Catalog memory cap:** the retained catalog limit counts UTF-8 bytes, including non-Latin titles, rather than characters.
- **Safer restores and phone setup:** wrong types are rejected even for never-configured settings, Settings navigation history is ignored on restore, and rejected phone connections are removed from the active set.
- **Watchlist changes never undo each other:** saving or removing a title while another save is still looking a title up could lose one of the two changes. Every change is now made one after another, off the main thread, and a save that's under way shows **Saving…** (a removal **Removing…**) until it's written.
- **A Watchlist save belongs to its profile:** a title pressed on one profile while the same title was still being saved for another profile (or before a backup was restored) is now saved for the profile on screen, instead of being dropped with the other one.
- **Two films with the same name are two films:** saving *Dune* (1984) while *Dune* (2021) was still being saved no longer saves only one of them. Titles are told apart by their IMDb or TMDB id first, and by name only when neither has one (then also by film or series, and year).
- **No keys in a saved title's pictures:** a title saved from Continue watching (or another app's row) keeps only pictures from public picture hosts and gets TMDB's for the rest, as other apps' picture links can hold a key (a rating poster's, a media server's) and the Watchlist is part of every backup.
- **Watchlist titles saved without an id:** a title 1.4 saved with neither an IMDb nor a TMDB id opens after a lookup again, instead of sending the player app a link it can't open.
- **Live TV preview after a channel that hangs:** a channel stuck on "Tuning…" could leave the guide's preview black for the channels after it, until you reopened the guide. The preview now takes a fresh picture surface when the old player still holds its own.
- **No more endless "Tuning…":** a link that connects but sends no picture for 15 seconds moves on to the channel's next link, and after the last one the guide says the channel isn't working.
- **Settings switches you can read:** a setting that's on now shows a filled, coloured switch with a dark knob, and one that's off an empty outline with a dim knob. Pale artwork keeps a clear colour, and changes to artwork colours, theme or profile refresh the switch fill immediately.
- **Look & theme:** the **Backdrop** and **Your wallpapers** rows below the atmosphere tiles can be reached with the remote again.
- **Service pages:** a title without its own picture shows the service's backdrop instead of keeping the previous title's.
- **Search:** typing on a keyboard (or a phone used as a remote) goes into the search field, even while **Voice** has focus.
- **Details:** *‹ Back to* adds the year when the previous title has the same name as the one on screen (a remake under More like this), and on a short title Top Cast and More Like This sit at the bottom of the card instead of over an empty band.
- **TV guide:** an upcoming programme reads *Today · 15:00 – 18:00*, without the start time twice.

### Fixes (first in the 1.4.1 beta)
- **No freeze after Live TV:** leaving the TV guide while a channel was still connecting ("Buffering…") could freeze Vesper for up to ~20 seconds, so Back seemed not to work. Old players are now released in the background.
- **Focus after a profile switch:** after picking another profile in *Who's watching?*, focus goes to the spotlight, so the first Down reaches the shelves.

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
