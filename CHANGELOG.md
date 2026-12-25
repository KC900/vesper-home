# Changelog

Release history for **Vesper Home** (`com.vesper.home`).

> [!TIP]
> The newest version is always at [releases/latest](https://github.com/KC900/vesper-home/releases/latest), and Downloader code **`4975548`** always grabs it too. Your settings stay intact.

| Version | Date | Summary |
|---|---|---|
| [v1.9.2](#v192) | 26 Dec 2026 | Nuvio collections as shelves on Home, the Home button and the screensaver on a Fire TV, See all on the streaming pages, dock shapes, typing on your phone in Search, a shelf for each list, a switch for the streaming services, films straight to their streams in Nuvio, Recently opened, menus next to what you hold, larger small print, a VPN mark |
| [v1.9.1](#v191) | 24 Dec 2026 | See all for add-on lists, new All apps and Live TV icons, a menu on the clock, more under a held OK, Night dim, What's new one by one, a shorter Settings, service page fix |
| [v1.9.0](#v190) | 21 Dec 2026 | More artwork and music buttons in Ambient, Song at the top, Evening mode in the screensaver, a second country, HDMI button and held Volume fixes |
| [v1.8.2](#v182) | 20 Dec 2026 | Toggle to show all shelves together again, on-time Bedtime support for Android 12/13, shelf-scroll fix, GPL-3.0 licence |
| [v1.8.1](#v181) | 19 Dec 2026 | Android 12/13 sleep timer crash fix, Compact Classic Down navigation fix |
| [v1.8.0](#v180) | 18 Dec 2026 | One shelf at a time, phone Home-button unlock (Android 13+), Interface size, Frost/Crystal/Basalt Finish, manual All apps sorting, gear quick menu, Bedtime & timed sleep, custom Spotlight sources, sharper Continue watching art, VesperTV support, 6-page Settings |
| [v1.7.2](#v172) | 16 Dec 2026 | Keep Home button enabled across in-app updates on Android 13+ |
| [v1.7.1](#v171) | 16 Dec 2026 | OK in Ambient opens Details, missing-player notice, screensaver in setup checklist |
| [v1.7.0](#v170) | 15 Dec 2026 | 7 new languages, Ambient as system screensaver, remappable remote buttons, custom Live TV app, 10-app dock |
| [v1.6.1](#v161) | 13 Dec 2026 | Keep shelf focus on refresh, keep spotlight speed in Evening mode, hide setup checklist, instant pinning of newly installed apps |
| [v1.6.0](#v160) | 12 Dec 2026 | Startup animation, in-app update banner, Search settings, gliding focus ring & Reduced motion, New at home, collection rows, encrypted backup secrets, add-on health, faster image loading, crash fallback screen |
| [v1.5.1](#v151) | 11 Dec 2026 | Google TV home screen fixes, HDMI input picker, Continue watching access fix, Polish |
| [v1.5.0](#v150) | 11 Dec 2026 | Stremio-compatible add-ons (Live TV & Watchlist), custom wallpapers, icon packs, hide Live TV, 8-app dock, Indian languages, lower memory use on Fire TV Sticks |
| [v1.4.0](#v140) | 9 Dec 2026 | Family profiles, 24 avatars & phone photos, For you in Spotlight, Backup & Restore, two-panel Settings, new icon |
| [v1.3.3](#v133) | 8 Dec 2026 | 1-click in-app updates, regional spotlight & catalogs, stability fixes |
| [v1.3.2](#v132) | 7 Dec 2026 | Fix Open sending Nuvio to its home screen instead of the title page |
| [v1.3.1](#v131) | 7 Dec 2026 | Grid & typography cleanup, clearer TV guide, more reliable My playlist |
| [v1.3.0](#v130) | 7 Dec 2026 | Custom IPTV playlists (M3U/XMLTV), on-device For you picks |
| [v1.2.1](#v121) | 7 Dec 2026 | App icon opens Home directly |
| [v1.2.0](#v120) | 6 Dec 2026 | Content language & region, Stremio & Open with…, hide Continue watching cards |
| [v1.1.3](#v113) | 6 Dec 2026 | Phone setup cleanup, weather race fix |
| [v1.1.2](#v112) | 6 Dec 2026 | TMDB read tokens everywhere, steadier phone setup, weather city, spotlight refresh timer |
| [v1.1.1](#v111) | 5 Dec 2026 | Custom icons for Vesper tiles, safe uninstall, setup checklist, update check |
| [v1.1.0](#v110) | 5 Dec 2026 | Phone setup (QR), °C / °F, Nuvio fork detection |
| [v1.0.0](#v100) | 3 Dec 2026 | First release |

---

## v1.9.2

*26 December 2026*

Your Nuvio collections on Home, each on a shelf of its own. The rows of Netflix and the others no longer stop at 20 titles. Four shapes for your dock, a phone to type on, and a shelf for every list you keep. Menus open next to the film you hold, so its picture stays in view.

### Your Nuvio collections on Home ([#21](https://github.com/KC900/vesper-home/issues/21))

Every collection becomes a shelf, with a tile for each folder. **OK** on a folder opens its lists as rows, and a long list ends with **See all**, up to 500 titles.

Export your collections in Nuvio, then pick that file on Vesper's phone page: **Settings → Backup & updates → Phone setup & backup (QR) → Nuvio collections**. The add-ons that fill the lists have to be in Vesper too. If one is missing, the folder says which.

- With **One shelf at a time** off, three shelves are on screen, and **Down** past the last one brings the next. At the Large size there are two.
- It works on the **Cinema Dock**. Classic doesn't show collections.
- Only lists from add-ons can be shown for now. A folder without one is left out, and the phone page says how many there are.
- Vesper doesn't sign in to Nuvio. After a change there, export and pick the file again.

### Home on a Fire TV

With Vesper's Home button service on, **Home** opens Vesper over Amazon's home screen. You may see Amazon's for a moment first. To stay there, press **Home** again as soon as Vesper is there. Switching the service on takes a computer, once ([how](docs/help-and-privacy.md#fire-tv-with-a-computer)). If you switched it on for **Remote buttons**, you get this too. Tried on a Fire TV Stick 4K Max with Fire OS 8.

### Ambient as a Fire TV's screensaver

A Fire TV shows Amazon's screensaver, whatever is set. With a computer, you can now put Vesper's Ambient in its place, over other apps too ([how](docs/help-and-privacy.md#vespers-ambient-as-its-screensaver)). **TV screensaver** in Settings says which of the two you have. It worked on our Fire TV Stick 4K Max with Fire OS 8.1, the only one we tried. It may not work on every Fire TV, and the way back hasn't been tried yet.

### Hide the streaming services

Turn off **Settings → Home & ambient → Streaming services shelf** and Netflix, Disney+ and the rest are gone from Home. In Classic, the Live TV tile next to them stays.

### See all on the streaming pages ([#10](https://github.com/KC900/vesper-home/issues/10))

The rows of Netflix, Disney+ and the other services stopped at 20 titles. A row that has more now ends with **See all**. **OK** opens it as a page of posters, up to 500 titles, and **Back** returns to the row. It needs your TMDB key. The Top 10 stays as it is.

Every **See all** page now shows as many posters in a row as fit across the screen. It used to stop at six and leave the right side empty.

### Dock shape

The apps on the Cinema Dock can be **Square** (as before), **Round**, **Wide** or **Pill**: **Settings → Home & ambient → Dock shape**. Wide and Pill show an app's own wide picture, or its icon if it has none. When many wide apps don't fit, they all get a little smaller together.

### Type on your phone

**Search** has a new button, **Phone**. **OK** shows a code. Scan it with your phone, on the same Wi-Fi, and type there: the results show on both, and a tap on your phone opens the title on the TV. The page comes from the TV itself. It only starts when you press the button, and stops when Search closes. It needs your TMDB key, as Search on the TV does.

### Each list on its own shelf

With **Settings → Home & ambient → Each list on its own shelf**, the Watchlist, For you and each add-on list get their own shelf, instead of one with a switch. It's off by default and works with **One shelf at a time** on the Cinema Dock.

### Films straight to their streams

In Nuvio (1.1.1 or later) and Nuvio Arc (1.2.0-arc.6 or later), **Open** on a film goes straight to its list of streams, where you pick one. Series still open on their own page, and so does a film when Vesper can't find its IMDb number in time.

### Recently opened

Some players, such as Stremio, don't tell the TV what you're watching. Then the last 12 films and series you opened from Vesper take the place of Continue watching. It has no progress, because the player doesn't share that. Hold **OK** on a card to remove it or clear them all, or switch it off under **Settings → Apps & Live TV**.

### Around the screen

- **Menus** open next to the card or app you hold, instead of in the middle.
- **Small print** is larger at the Normal and Large sizes, and names of the cast get two lines.
- **Details** says when a film would be done if you started it now.
- **Ambient** shows the film's own logo, bottom left and top left by turns, and its picture no longer drifts the same way every time.
- **Frost:** the pale shine across the top of your apps' pictures is gone, on the dock and in All apps. Their thin edge stays.
- **Lists with only posters** get a wide picture on their cards where there is one, instead of the middle of the poster.
- **Continue watching:** the line that added up how long you'd need to catch up is gone. With more profiles, one row in the menu asks whose title it is, instead of three.
- **All apps:** hold **OK** on an app you installed for **Uninstall**.
- **VPN:** a small mark next to the clock while a VPN is on ([#20](https://github.com/KC900/vesper-home/issues/20)).
- **Messages** look like the rest of Vesper, instead of Android's grey bubble.

### Holding Volume: not solved yet ([#5](https://github.com/KC900/vesper-home/issues/5), [#19](https://github.com/KC900/vesper-home/issues/19))

On some TVs a held Volume button still moves only one step while the **Vesper Home button** is on. That isn't solved yet, and we're still working on it. **Settings → Device & remote → Home screen & button** already has a first try, **Fix for holding Volume**, off by default. With the real remote of our Fire TV Stick 4K Max it made no difference, so don't expect much of it yet.

### Fixes

- A film's logo in black couldn't be read on Vesper's dark screens. Its name shows instead.
- On Details, the number in the rating box stood to the right while the rest stood left.
- In Search, a film without a year stood slightly lower than the ones beside it.
- The streaming pages and **See all** didn't follow **Screen edge margin**. Now they do.
- On Android 14, Settings could say that Continue watching was allowed when it wasn't.
- On the streaming pages and in **See all**, a film's big picture and logo waited behind all the posters. They now go ahead of posters still waiting to load.
- In **See all**, going down very fast could move the highlight sideways while more titles were loading. It now stays in its column and waits for them.
- On a Fire TV, Vesper said its Ambient comes on by itself over Home. Amazon's own screensaver can start first, and on our Fire TV Stick 4K Max it does. Vesper now says so.
- In Classic in German, "TV-Programm" was a hair too wide for the Live TV tile.
- In Polish, "Zobacz wszystkie" (See all) didn't fit on its card. It gets two lines.

*Tried as betas on an NVIDIA Shield (Android 11), a Chromecast with Google TV (Android 14) and a Fire TV Stick 4K Max (Fire OS 8.1). The VPN mark was tried with a real VPN on the Shield.*

---

## v1.9.1

*24 December 2026*

Lists from your add-ons now open in full, the clock has a menu of its own, and a held **OK** does more on Home's buttons. All apps and Live TV get new icons, the highlight is thinner with a light that runs around it once, and Night dim darkens Home for late evenings.

### See all ([#10](https://github.com/KC900/vesper-home/issues/10))

A list from an add-on on the Watchlist shelf can end with a **See all** card. **OK** opens the whole list as a page of posters, six in a row, up to 500 titles. **OK** on a poster opens its details, and holding **OK** gives the same choices as on Home.

The card shows when the add-on sends its list in pages, or when its first page holds more than the 30 titles on the shelf.

### The look of Home

- **All apps** is now a star among dots, in the colour of the artwork.
- **Live TV** on the Cinema Dock is a small TV with the same star. An icon you uploaded yourself stays.
- **The highlight** is thinner and sits right against the icon. When it lands on the Cinema Dock, **More info** or a button at the top, a light in the artwork's colour runs around it once.
- **Apps and All apps** open out of their own tile where the TV allows it. When you come back, one soft ring shows where you were.
- **The welcome** ends on Home: its star flies to **All apps** and becomes that button. In Classic, or with your own All apps icon, it fades into Home.
- **The Spotlight** now also keeps rotating while you rest on **All apps** in the Cinema Dock. On **Live TV** it stays put.
- With **Reduced motion** on, nothing flies, runs or grows.

### The clock at the top left

**Up** from **More info** now goes to the clock instead of Search. Search is to the **Right** of it. Press **OK** on the clock for **Date** (new, off by default), **Weather**, **Song at the top** and **24-hour clock**. The date is also in **Settings → Home & ambient**.

### Hold OK for more

A short press does what it always did. Holding **OK** adds:

- **Profile picture:** switches to the other profile, or lists the names when there are three or more.
- **Search:** starts listening straight away. The first time, Android asks whether Vesper may use the microphone.
- **HDMI:** goes to the input you last picked in Vesper.
- **All apps:** offers the last app you opened that isn't on the Cinema Dock.
- **The gear:** two new rows. **Night dim** makes Home about a quarter darker until the morning, also after a film. **Bluetooth** opens the TV's page for remotes and headphones, on TVs that let Vesper open it.

Night dim covers Home, Search, All apps, the service pages and Ambient. The TV guide, Settings and other apps keep their own brightness.

### What's new, one by one

After updating, a small card on Home offers to show what's new, one thing at a time. It stays until you answer it. Later, it's under **Settings → Backup & updates → What's new**.

### A shorter Settings

- Rows that don't apply are hidden. **Your wallpapers** only shows with that backdrop, for example, and **Install Live TV in Nuvio** only while Live TV opens Vesper's own guide.
- **Spotlight filters** and **TV tweaks & storage** are closed until you press **OK** on them. **Search settings** opens them for you.
- Going back to a page puts you on the row you left.
- **TV add-ons** is gone, because it opened the same menu as **Add-ons**.

### Updates

Each version now has its own release on GitHub, and Vesper looks for the newest one. The permanent [`latest`](https://github.com/KC900/vesper-home/releases/tag/latest) release keeps getting every version too, for TVs on 1.9.0 and older and for Downloader code **`4975548`**.

### Fixes

- **Service pages:** Rows moved up over the title and the picture when you scrolled down (since 1.8.0, reported on Reddit). They now stop below the title.
- **Service pages:** A poster without a year under it sat slightly lower than the ones beside it.
- **Live TV links from other apps** (`vesper://guide`) could replace your saved Live TV address. Now a link can't change it. If one already did, clear the address under **Advanced** on the phone page and save.
- **Device & remote** in Settings measured the storage of every app as soon as you opened the page. It now waits until you open **TV tweaks & storage**.
- **The privacy page** missed three connections, and names them now: Home fetches the public Live TV lists from GitHub while Live TV is on Home, Vesper asks Metahub (Stremio's public pictures) for a wide picture when a title has none, and posters and logos also come straight from the picture sites your player apps, add-ons and channel lists link to. The app itself didn't change here.

### Not fixed yet

- **Holding Volume** still moves one step on some TVs while the **Vesper Home button** is on. The fix in 1.9.0 didn't help on a Hisense TV and a Google TV with Android 14 ([#5](https://github.com/KC900/vesper-home/issues/5)), and most likely doesn't on a Xiaomi either ([#19](https://github.com/KC900/vesper-home/issues/19)). With the Vesper Home button off, holding works as usual.

*Tried as betas on an NVIDIA Shield (Android 11), a Fire TV Stick 4K (Fire OS 8.1) and a Chromecast with Google TV (Android 14). The Bluetooth row works on the Shield and the Fire TV, and the Chromecast doesn't show it. Not tried on a TV: holding **OK** on HDMI, since none of the three has an HDMI input, and on the profile picture.*

---

## v1.9.0

*21 December 2026*

Ambient gets more artwork and stays readable on bright backdrops, your remote's music buttons work while it's up, and Home can show the song that's playing. Also adds a second country for the Spotlight and service pages, brings Evening mode to the screensaver, and fixes the HDMI button after a restart and holding Volume on some TVs.

### Ambient

- **More artwork:** When a movie or show comes back around in Ambient, it can show another clean backdrop from TMDB, without text. Needs a TMDB key.
- **Readable on bright art:** On a bright backdrop, the clock and the title get a soft shade behind them.
- **Your music buttons:** In Home's Ambient, Play/Pause, Next, Previous, Fast-forward and Rewind on the remote now go to Android, which passes them to the app that's playing, and Ambient stays on screen. The TV's own screensaver still closes on any button.

### Song at the top

**Settings → Home & ambient → Song at the top** shows what's playing: **Song and artist**, **With the cover** or **Only the cover** (off by default). It sits in the clock capsule on Home and as a quiet line in Ambient.

- It needs Android's **Notification access**. Vesper asks, then switches it on for itself over the TV's own debugging. Where that doesn't work (Google TV on Android 13 and later, or with debugging off), it opens the TV's own Notification access page.
- **Not on Fire TV:** A Fire TV doesn't let Vesper switch Notification access on, and Settings says so when you pick a choice.
- Vesper only reads what the playing app shares about its music (title, artist and cover), not your notifications, and nothing leaves the TV.

### Screensaver and Spotlight

- **Evening mode in the screensaver:** With **Evening mode** on, Vesper's Ambient as the TV's screensaver now also dims and warms after sunset. Not on Fire TV, which always shows Amazon's own screensaver.
- **Spotlight keeps rotating:** Resting on a Cinema Dock app or on the top bar's buttons now moves the Spotlight on to its next title, as **More info** already did. On **Live TV** and **All apps** it stays put.
- **A second country ([#17](https://github.com/KC900/vesper-home/issues/17)):** **Settings → Spotlight & feeds → Second country**, under Language & region (off by default). Movies and series made there take turns with your region's in the Spotlight, labelled "From \<country\>", and service pages get **Series from** and **Movies from** rows for it. Release dates and streaming services still follow your main region. Needs a TMDB key.

### Ad & tracker blocking

Only a NextDNS setting now counts as on. If the TV already uses another private DNS (AdGuard, Cloudflare and others), turning blocking on names it and asks before replacing it. Before, Vesper could count any private DNS as NextDNS and switch it off.

### Fixes

- **HDMI button missing after a restart ([#18](https://github.com/KC900/vesper-home/issues/18)):** Reported on a Xiaomi MiTV-MOOR2 (Android 11), which registers its HDMI inputs after Vesper starts, so the button stayed hidden until something rebuilt Home. Home now notices the inputs arriving. Not tested on that TV.
- **Holding Volume moved only one step ([#19](https://github.com/KC900/vesper-home/issues/19)):** Reported on a Xiaomi TV (Android 11) and on Hisense U7N and U6N TVs (Android 12). On some TVs, Android drops the repeats of a held button while an accessibility service such as the Vesper Home button is on. Vesper now steps the volume itself, but only when no repeats arrive, and stops when you let go. It's automatic, with no setting. Not tested on an affected TV; on TVs that repeat normally it stays out of the way.
- **Ambient's clock** could cut off its last digit. It's whole now.
- **Live TV's picture:** Leaving Ambient on the Live TV tile showed the last movie's backdrop instead of Live TV's own picture, and a backdrop still on its way could replace it. Without movies (no TMDB key, or offline), moving from Live TV to an app left Live TV's picture up.
- **Ambient started while you were browsing** right after the TV woke and corrected its clock.
- **Ambient could show titles from the profile you just left.**
- **Back after a trailer:** In YouTube for Android TV, Back from a trailer opened YouTube's own menu. Vesper now asks the YouTube app to close when you leave the trailer, so Back takes you straight to Vesper. Seen on an NVIDIA Shield. Not tested with YouTube for Fire TV.
- **Search:** Closing Search before its results arrived, then opening it again, showed no titles.
- **Voice search** wrote what you said into Android's log. It doesn't anymore.
- **More info:** Two long presses on Play could open the **Open with** menu twice, and the player list could briefly stall a slow TV.
- **A person's page** could keep the previous person's biography.
- **A new TMDB key** didn't refresh service pages that had already loaded without one.
- **Service pages** ignored **Colours from artwork** being off, and an older title's colour could arrive last and win.
- **Live TV quality:** When every stream was taller than your screen, the tallest was picked; now it's the least tall. A stream with sound only no longer wins over one with a picture.
- **Live TV guide:** Big playlists (more than about 6,700 channels), or guides that list only some of their channels, could leave the last channels without a schedule. Each channel now keeps at least now and next. A channel's schedule was sometimes downloaded twice, and an add-on link could empty the channel list.
- **Live TV links from other apps** (`vesper://guide`) could set any text as the country. Now only a country code, your playlist or an add-on list is accepted.
- **Live TV cache files** could be left half-written if the TV turned off mid-write.
- **Update check:** A check right after waking, before the network was back, counted as the day's check. It now tries again an hour later.
- **Menus:** A quick second **OK** could pick twice.
- **Profile names** cut at 24 characters could split an emoji in half.
- **Settings' small icons** sat slightly low on Android 8 and 9. Checked on a computer only.
- **Phone setup page:** A device sending endless header lines could keep it busy. It now gives up after 10 seconds.
- **Accessibility description:** Android's settings now say that the Vesper Home button also acts on a held Volume button.

After updating, a one-time **What's new** card shows the highlights.

*Tested as betas on an NVIDIA Shield (Android 11), a Fire TV Stick 4K (Fire OS 8.1) and a Chromecast with Google TV (Android 14). Not yet seen on a TV: Evening mode in the screensaver after sunset, Song at the top on Google TV with music playing, and the #18 and #19 fixes, since none of these TVs has those problems.*

---

## v1.8.2

*20 December 2026*

Adds a toggle to show all shelves together again, adds exact-alarm support for Bedtime and sleep timers on Android 12/13, fixes a shelf-scroll glitch, and moves the project to GPL-3.0.

### Show all shelves together again

Turn off **Settings → Home & ambient → One shelf at a time** (under Cinema Dock layout) to restore the 1.7.2 behaviour where pressing **Down** from the dock opens Continue watching, Watchlist/For you, and streaming services all together.

- The title above the shelves shrinks slightly to make room (and a bit more at **Large** size with **Extra large** margins).
- **One shelf at a time** stays on by default and is hidden in Classic layout (Classic doesn't change). Your choice is remembered if you switch layouts.
- After updating, a one-time **What's new** card points you to the toggle.

### Fixes

- **Shelf scrolling past the first card:** Pressing **Right**, **Back**, **Down** quickly (with Reduced motion off) could leave the row sliding after focus reset to card 1, pushing the focused card off-screen. Fixed.
- **Late Bedtime & sleep timer on Android 12 and 13 ([#8](https://github.com/KC900/vesper-home/issues/8)):** Reported on a Hisense TV with Android 12, where timers ran about ten minutes late. Vesper now requests Android's **Alarms & reminders** permission (usually granted automatically on Android 12/13) so the TV can turn off on time. Checked on a computer only, not yet on a real Android 12/13 TV.
  - The first timer right after updating may still run about ten minutes late.
  - If **Alarms & reminders** is turned off for Vesper, timers may run about ten minutes late again (and power-saving mode can delay them further).
  - Nothing changes on Android 14+ or on Android 11 and older (like the Shield).

### Licence

From v1.8.2 onwards, Vesper Home is licensed under **GPL-3.0** ([#15](https://github.com/KC900/vesper-home/issues/15)). Some parts, including the themes, are based on [Veil](https://github.com/trbrnt/Veil) (GPL-3.0) by trbrnt, by way of Horizon Home Kit. Notices are in [`NOTICE`](NOTICE) and inside the app. Nothing changes in how you use Vesper.

**Earlier versions:** 1.0.0 to 1.8.1 were labelled MIT, but since they include the same Veil-based parts they are GPL-3.0 too. Their source stays on GitHub via [tags](https://github.com/KC900/vesper-home/tags) v1.3.3 to v1.8.1, and for earlier versions by commit: [1.0.0](https://github.com/KC900/vesper-home/tree/594190b6e6660c249836d767b53ef94f671299b3) · [1.1.0](https://github.com/KC900/vesper-home/tree/a6dd7ad2408423a81d106187901ea28c80cd4886) · [1.1.1](https://github.com/KC900/vesper-home/tree/fdfce90eb6d0cfa702eba1d31cb3b0b11512b311) · [1.1.2](https://github.com/KC900/vesper-home/tree/cc2e21a016e038121faf7186373965ddd409cb1f) · [1.1.3](https://github.com/KC900/vesper-home/tree/23f3be0c3b05f0ad41b784764b8a0ac758350a7c) · [1.2.0](https://github.com/KC900/vesper-home/tree/722865f7e154dce94195818bdcaf410a7d47060b) · [1.2.1](https://github.com/KC900/vesper-home/tree/195a88c34c7e5de4c95e059f9e58590b6bc9f811) · [1.3.0](https://github.com/KC900/vesper-home/tree/fc20d29d993006f3c2158d58eb7660e744a67ade) · [1.3.1](https://github.com/KC900/vesper-home/tree/319afd106e9b9b7ebe023195779546ec8567d330) · [1.3.2](https://github.com/KC900/vesper-home/tree/5d4114ea956958fcfe4fe023c30b94e1d7c2aabc).

*The all-shelves toggle and shelf-scroll fix were tested on an NVIDIA Shield, Fire TV Stick 4K and Chromecast with Google TV. The Android 12/13 Bedtime timing fix was checked on a computer only.*

---

## v1.8.1

*19 December 2026*

Fixes the Android 12/13 sleep timer crash and Down navigation from Continue watching at Compact size.

### Fixes

- **Sleep timer crash on Android 12 and 13 ([#8](https://github.com/KC900/vesper-home/issues/8)):** Setting a sleep timer (or entering Bedtime's last hour) crashed Vesper back to Home on Android 12/13. Fixed with **Vesper Home button** or working Network debugging; timers could still run up to about ten minutes late on 12/13 (made exact in v1.8.2 when Android's **Alarms & reminders** permission is allowed). The one-minute notice can come late too, or not at all. The timer stays visible on Home so you can still extend or cancel it. Android 14+, Android 11 or older, and Fire TV aren't affected. Tried in the Android TV 14 emulator and in checks on a computer, not on a real Android 12/13 TV.
- **Down from Continue watching at Compact size ([#14](https://github.com/KC900/vesper-home/issues/14)):** In Classic layout at Compact size, pressing **Down** landed on the second card of the row below instead of the card straight underneath. Fixed.

---

## v1.8.0

*18 December 2026*

Big update for Home, look, and TV controls: one shelf at a time on Home, scalable UI sizes, three panel finishes, phone-based Home button unlock on Android 13+, Bedtime & quick menu, custom Spotlight sources, VesperTV support, and cleaner 6-page Settings.

### Layout & look

- **One shelf at a time:** On Cinema Dock, pressing **Down** opens one shelf at the bottom with the title and backdrop full-size above it. **Down** and **Up** step between shelves, **Back** returns straight to the dock, and each shelf remembers your position until you return to the dock. Classic layout still shows all rows at once.
- **Interface size ([#11](https://github.com/KC900/vesper-home/issues/11)):** Pick **Compact**, **Normal** or **Large** under **Settings → Home & ambient → Interface size** (8, 7 or 6 whole cards per shelf, scaling text, cards and the dock across every screen). Titles and outer margins stay the same so artwork isn't squeezed. Large requires Cinema Dock.
- **Finish:** Pick a button/panel style per profile under **Settings → Look & feel → Finish** (works with all themes):
  - **Frost:** The default dark glass.
  - **Crystal:** Clear glass that bends the backdrop along its edges on Android 10+ and auto-darkens over bright artwork so text stays readable.
  - **Basalt:** Solid matte dark stone for maximum contrast.
- **Sharper Continue watching backdrops:** Selecting a Nuvio title now loads TMDB's full-size backdrop instead of scaling up a small episode thumb or poster (requires your TMDB key; cards keep Nuvio's thumbnail). Titles from other apps still use the art they provide.

### Controls, timers & phone unlock

- **Unlock the Home button from your phone (Android 13+):** On Android 13+ devices like Chromecast with Google TV, Android restricts the sideloaded **Vesper Home button** Accessibility service (choosing the default launcher is a separate step). Instead of needing a PC, pick **With your phone** in the setup checklist (or under **Settings → Device & remote → Home screen & button**), enter the 6-digit pairing code from Wireless debugging, and Vesper unlocks it and turns Wireless debugging back off. Requires Wireless debugging and Wi-Fi; if setup stops halfway, turn Wireless debugging off manually ([steps](docs/help-and-privacy.md#unlock-the-home-button-with-your-phone); not applicable on Fire TV).
- **Quick menu behind the gear:** Hold **OK** on the gear icon on Home for **Turn off**, **Sleep timer**, **Wi-Fi**, **Sound**, **Recent apps**, and system settings. Unsupported items are hidden automatically (for example, **Recent apps** needs **Vesper Home button** running on a TV with Android TV recents like the Shield, and **Sound** is hidden on Shield and Fire OS 8).
- **Timed sleep & daily Bedtime ([#8](https://github.com/KC900/vesper-home/issues/8)):** Hold **OK** on the gear for **Sleep timer → Choose a time…** (half-hour steps up to 12 hours ahead), or set a daily **Bedtime** under **Settings → Device & remote**. A countdown with a moon icon appears on Home an hour beforehand so you can extend or cancel for tonight (you can still turn the TV back on). Turning the TV off needs **Vesper Home button** (Android 9+) or **Network debugging** on Shield/Android TV, and **Vesper Home button** on Google TV 13+ (which has no Network debugging). On Fire TV, Network debugging alone can't power off the TV and power-off via the ADB-enabled service hasn't been tested yet ([What works on each TV](README.md#what-works-on-each-tv)).
- **Manual sorting in All apps:** Hold **OK** on an app and pick **Change order** to reorder apps inside their group (Watch, Play, Listen, Tools) with the arrows. Untouched groups stay A–Z; newly installed apps append at the end of custom-ordered groups. Order is shared across profiles and included in backups.

### Spotlight, VesperTV & Settings

- **Spotlight from your own lists ([#4](https://github.com/KC900/vesper-home/issues/4)):** Under **Settings → Spotlight & feeds → Titles from**, feed Spotlight (and Ambient) from **Continue watching**, **Watchlist**, or a movie/series add-on list instead of Vesper's picks. Lists show in their own order per profile (falling back to Vesper's picks when empty).
- **VesperTV integration ([#9](https://github.com/KC900/vesper-home/issues/9)):** [VesperTV](https://github.com/NoXqc/VesperTV) (a separate open-source IPTV/media player) now works with Vesper Home: open titles directly via **Open in VesperTV** / **Open with…** or as your default **Player app**, resume Continue watching items, or point the **Live TV** tile to it. Opening titles required VesperTV 1.0.77+ (at release, test build 1.0.77-dev.1331+). Thanks to VesperTV's developer for adding support.
- **6-page Settings:** Reorganized so the left sidebar fits on one screen (**Profiles**, **Look & feel**, **Home & ambient**, **Spotlight & feeds**, **Apps & Live TV**, **Device & remote**, **Backup & updates**). Key moved paths: **Home screen & button**, **Remote buttons** (including the Shield Netflix switch), and **Biggest apps** are under **Device & remote**; **Hidden items** is under **Apps & Live TV**; phone setup, TMDB key, and the setup checklist are under **Backup & updates**. Multi-choice settings open a clean picker, **Left** always jumps back to the sidebar, and per-profile settings show a small profile badge when multiple profiles exist. Existing settings migrate automatically.

### Fixes

- **Sleep timer reliability:** Improved Android 12+ timing while Vesper is running (with Android 12/13 crash and exact-alarm timing refined further in v1.8.1 and v1.8.2). Also fixed timers firing right after waking a TV that was already turned off (timers >15 minutes late are now dropped), failing without Network debugging when **Vesper Home button** is enabled, silently accepting a timer when the TV can't be turned off, drifting when the TV clock adjusts after boot, and leaving an old timer active after changing it.
- **Streaming service context menu:** Pressing **Down** in the long-press menu on a service page no longer drops focus out of the menu.
- **Wrong title ID from add-ons:** When TMDB didn't know an IMDb ID and fell back to a name search, Details could attach the wrong film's ID. Watchlist and players now only receive the title's own ID.
- **Continue watching accuracy:** Watchlist-only items published by apps like VesperTV are filtered out of Continue watching (so they don't crowd out real progress or trigger "Because you watched"). Episodes shared without season/episode numbers now resolve as series instead of movies.
- **Player name messages:** Services without a TMDB key no longer say "Nuvio isn't installed" when using Stremio or VesperTV, and Classic layout labels now show your actual player name.
- **Back from system settings:** Pressing **Back** from Wi-Fi/system settings opened through Vesper now returns cleanly to Vesper Home (including on Fire TV).
- **Settings accent consistency:** Changing Spotlight backdrops behind Settings no longer mixes old heading colours with new switch colours.
- **Dock order strip overflow ([#13](https://github.com/KC900/vesper-home/issues/13)):** With 8+ docked apps or long names, icons now stay clipped cleanly inside the dock order box in All apps.
- **Classic Back focus:** Pressing **Back** on Classic Home without a TMDB key (or after closing What's new) now returns focus to the first card instead of stalling or jumping to the top-right corner.
- **UI polish:** Watchlist cards omit the year instead of truncating it ("20…"), and Search/Person rows clip cleanly at the panel edge instead of leaving a hard strip.

---

## v1.7.2

*16 December 2026*

### Fixes

- **Keep the Home button enabled across updates on Android 13+ ([#9](https://github.com/KC900/vesper-home/issues/9)):** Updating with **Install now** on Android 13+ used to make Android disable and lock **Vesper Home button**. Vesper now hands updates to Android through a different installer path so Accessibility stays enabled.
  - Updating *to* 1.7.2 can still trigger the lock one last time since the older installed version runs the install ([recovery steps](docs/help-and-privacy.md#troubleshooting)). Future updates leave it alone.
  - Android 12 and older (like the Shield) weren't affected.

---

## v1.7.1

*16 December 2026*

Pressing OK in Ambient now opens the title on screen, missing-player launches show a clear message, and TV screensaver is included in the setup checklist.

- **OK in Ambient opens Details:** Press **OK** while Ambient (or the **Vesper Ambient** screensaver started over Home) is showing a movie/show to open its Details page; **Back** returns to Home. Volume/mute leave Ambient running, other keys wake Home, and over other apps **OK** simply wakes the TV. Custom wallpapers have no details page.
- **Screensaver in setup checklist:** Added **TV screensaver** under **Customize** so new setups can find it easily (hidden on Fire TVs locked to Amazon's Ambient Experience).
- **What's new card:** Unchanged from 1.7.0.

### Fixes

- **Missing player message:** Clicking **Open** with neither Nuvio nor Stremio installed (or when a chosen player is uninstalled/broken) now tells you instead of doing nothing.
- **Ambient title mismatch:** Ambient's first minute now always shows the title and Details page matching the current backdrop (even when started from a shelf card, service page, or custom wallpaper).
- **Long-press waking Ambient:** Holding a button to exit Ambient no longer also moves focus on Home.
- **Focus ring after returning:** Returning from a streaming service page or the system screensaver now restores the focus ring on the selected card.
- **Faster add-on list updates ([#12](https://github.com/KC900/vesper-home/issues/12)):** Home now refreshes add-on lists roughly every 30 minutes while open, and **Reload now** fetches list titles too.
- **Less Spotlight repetition ([#12](https://github.com/KC900/vesper-home/issues/12)):** Fresh Spotlight batches prioritize titles that weren't in the previous batch, and **New titles every** now explains its fixed schedule (e.g. every 6 hours = 0:00, 6:00, 12:00, 18:00).
- **Dutch wording:** Local Spotlight badge changed from *Herkomst: België* to *Uit België*.

---

## v1.7.0

*15 December 2026*

Adds 7 interface languages, Ambient as a system screensaver, remappable remote buttons, custom Live TV app launching, a 10-app dock, and per-app Continue watching filtering.

### Screensaver

- **Ambient as the TV's screensaver:** Set under **Settings → Device & storage → TV screensaver** so Vesper's Ambient runs when the TV goes idle over any app (using your wallpapers if selected, otherwise Spotlight artwork, rotating every minute). Turning off *Art-Frame backdrop rotation* leaves a moving clock on black for OLED panels.
- **Setup & reverting:** On Android TV, pick **Vesper Ambient** in the TV's screensaver settings. Where they don't (Google TV), **Use Vesper's Ambient** sets it via network debugging, and **Give it back to the TV's own** restores your previous screensaver. Over ADB: `adb shell settings put secure screensaver_components com.vesper.home/.AmbientDream`.
- **Fire TV:** with Amazon's Ambient Experience, a Fire TV shows Amazon's screensaver whatever is set, so the row reads **Fire TV's own** and says why. Vesper's in-app Ambient still works over Home (**Ambient mode after**).
- **Artwork source:** Uses Spotlight artwork from your existing TMDB key, reusing what Home saved when it can (no new service or address). Without a key, it shows your wallpapers or just the clock.

### Languages

- **7 new languages:** Dutch, French, German, Italian, Spanish ([#3](https://github.com/KC900/vesper-home/issues/3)), Portuguese (Brazil) ([#6](https://github.com/KC900/vesper-home/issues/6)), and Polish ([#2](https://github.com/KC900/vesper-home/issues/2)). Menus follow your TV's language automatically (Portugal Portuguese uses Brazilian Portuguese; unsupported languages fall back to English). TMDB titles/descriptions still follow **Content language**.
- **Translation note:** Translated with AI, checked by two independent AI reviews, and looked at on a TV in every language. If something reads off, open a [GitHub issue](https://github.com/KC900/vesper-home/issues).

### Remote

- **Remappable remote buttons:** Under **Settings → Device & storage → Remote buttons**, bind up to 12 spare buttons to open an app, **All apps**, **Live TV**, Vesper settings, **Vesper Home**, or do nothing at all (works inside any app, included in backups). Core keys (Home, Back, D-pad, OK, volume, mute, power) can't be overridden. On Shield, the Netflix button can be remapped without disabling Netflix.
- **Requires Home button service:** Uses the existing **Vesper Home button** accessibility service (doesn't read the screen; unmapped keys pass through untouched). Fire TV doesn't expose this service in Accessibility settings, and Amazon always intercepts the Home button.
- **System settings shortcut:** Added at the bottom of Settings' left sidebar (using your device's name, like *Shield settings*), and accessible by holding **OK** on Home's gear icon.
- **Hide HDMI button:** Added **Layout & weather → HDMI button** to hide the HDMI shortcut on TVs that expose inputs.

### Home & Live TV

- **Open Live TV in another app:** Set **Settings → Live TV → Live TV opens** to launch another app (like Nuvio or an IPTV player) from the Live TV tile and any mapped Live TV button. Hides Vesper's live preview/On now badge, and falls back to Vesper's guide if that app is uninstalled.
- **Blurred backdrop behind Settings:** Home now dims and blurs softly behind the Settings panel (clearing temporarily on **Look & theme** so you can preview changes).
- **10-app Cinema Dock:** Increased from 8 to 10 pinned apps (Classic apps row scrolls).
- **Filter Continue watching apps:** Under **Settings → Apps & sources → Apps that fill in**, untick apps whose Watch Next items you don't want on Home.

### Fixed in 1.7.0

- **A Settings change that can't work on a Fire TV now says so plainly,** instead of asking to turn on network debugging that's already on (Fire TV).
- **The Home screen row reads Fire TV,** not Google TV (Fire TV).
- **Uninstall Vesper opens Android's uninstall screen,** instead of stopping at a Google home screen the TV doesn't have (Fire TV).
- **Live TV fallback links:** When a channel's first stream connected without video, Vesper now cleanly releases it before trying backup links instead of failing them all at once (Shield).
- **Search settings:** Matches device-specific settings names (e.g. *Shield settings*) and aliases like *Shield*, *TV settings*, *Android settings*, and *Netflix* for **Remote buttons**.
- **Shield Input Viewer:** Moved under **Tools** in All apps instead of **Watch**.
- **Details button jump:** **Close** no longer shifts horizontally when *+ Watchlist* switches to *✓ Saved*.
- **Anime & animation order in Continue watching ([#7](https://github.com/KC900/vesper-home/issues/7)):** Anime and animated titles no longer get pushed to the end of the row or tagged as *Kids*.

---

## v1.6.1

*13 December 2026*

Keeps your focus position across Home refreshes, preserves custom Spotlight timing in Evening mode, lets you hide the setup checklist, and detects newly installed apps without restarting.

- **Keep focus on refresh:** Refreshing shelves when returning to Home no longer knocks focus up to Search (including during Fire TV's bursts of app-change broadcasts). Shelves preserve your card and scroll offset, and redraw only when visible data changes. After a refresh, Up and Down wait briefly for the cards to settle.
- **Spotlight speed after sunset:** Custom speeds set in **Spotlight & For you → Change title every** now hold in Evening mode too (only the default slows from 12 s to 20 s). Background refreshes no longer reset the rotation timer.
- **Hide setup checklist ([#5](https://github.com/KC900/vesper-home/issues/5)):** Added a **Hide setup checklist** toggle at the bottom of the checklist (TV-wide, excluded from backups). Still reachable anytime under **Apps & sources → Setup checklist** or via Search settings.
- **Newly installed apps:** an app installed while Home was away can now be pinned without restarting Vesper. All apps and a search that's open follow along too, also when you uninstall an app from its App info. With **Player app** on Auto, Vesper picks its player again when you're back. If a different Nuvio app takes priority, Open and Continue watching follow it. Uninstalled apps no longer leave ghost tiles behind.
- **Welcome & update notice fixes:** Pressing a button during the startup welcome only skips it without moving Home focus behind it. Volume and mute still work while it plays. The update notice waits if you leave Home while it's fading in, and the update dot clears immediately when **Install now** finds you're already up to date.
- **What's new card:** Unchanged from 1.6.0.

---

## v1.6.0

*12 December 2026*

Polish, speed and safety release: startup animation, Home update banner, Search settings, gliding focus ring with Reduced motion, regional *New at home* & collection rows, passphrase-encrypted backup secrets, add-on health, faster image loading, and a crash fallback screen. No new shelves, badges, or outside services.

### Welcome & updates

- **Startup welcome animation:** Shows a ~5-second starry Vesper intro on cold start or wake (skippable with any button except volume/mute; fades in/out with Reduced motion; toggleable under **Settings → Layout & weather → Welcome animation**).
- **Update notice on Home:** When the daily GitHub check finds a new stable release (with **Check for updates** enabled), Home shows a one-time prompt once idle with **Later** focused by default and **Install now** opening **About & updates**.

### Home & Details

- **Gliding focus ring & column alignment:** One smooth ring glides across shelf cards, **Up/Down** land directly above/below the focused column, and focus stays on the same tile when services or Classic apps redraw.
- **Reduced motion:** Per-profile toggle under **Settings → Look & theme → Reduced motion** disables the gliding ring, card zoom, smooth scrolling, shelf slides, edge nudge, and backdrop drift.
- **Auto-contrast over bright backdrops:** Measures brightness behind the title and clock and adds a soft gradient only when needed (dark art stays untouched).
- **New at home:** Spotlight highlights digital releases from the last 45 days in your content region (falling back to newest releases if a region has too few).
- **Ambient & search fixes:** Ambient waits until Details, Search, Settings, or pickers close; blank TV app banners fall back to icon + name in All apps; new searches always start scrolled to result #1.
- **Details date note & collections:** Adds a compact regional release/air-date note under the title, and prepends **More from \<collection\>** (in chronological order) ahead of **More like this**.

### Settings, safety net & backups

- **Search settings:** Voice or keyboard search at the top of Settings (or via the remote's Search key) with everyday synonyms ("wifi", "screensaver", "celsius") that jumps directly to the setting. Never indexes API keys or private links.
- **Add-on health:** **Settings → Apps & sources → Add-ons** (and **Live TV → TV add-ons**) shows when each add-on last worked or what failed, based on normal requests (no background polling).
- **Cleaner Settings backdrop:** Hides Home's clock, buttons, text and shelves while Settings is open so nothing peeks around the panel edges.
- **Crash safety net:** If Home crashes 3 times in 5 minutes, the next launch opens a plain recovery screen listing your apps, **Android settings**, **Vesper settings**, **Try Vesper again**, and a local one-line error summary for bug reports (nothing is uploaded).
- **Encrypted backup secrets:** When including keys/private links in a backup on the phone page, you can lock them with a passphrase (8+ characters, AES-256-GCM via PBKDF2 with 310,000 rounds). Restores validate the encrypted block before changing anything on the TV.

### Faster images

- Decodes cached local images on dedicated threads so they never wait behind network downloads.
- Prioritizes the Spotlight backdrop/logo first, then visible cards, then off-screen cards; deduplicates shared image requests and cancels stale ones when scrolling or leaving a screen.
- Reserves a dedicated slice of the image cache for full-screen backdrops (24, 32 or 48 MB depending on device RAM) so they don't evict posters.

---

## v1.5.1

*11 December 2026*

Google TV launcher fixes (verified on Chromecast HD, Android 14), multi-HDMI picker, Continue watching permission fallback, and Polish language/region.

- **Google TV launcher fixes:** Fixed **Uninstall Vesper** and **Go back to the Google TV home screen** targeting Google TV's actual launcher instead of Android TV's empty stub. Hid the unused **Google TV recommendations** toggle on Google TV.
- **Google TV 13+ note:** Android 13+ Google TV has Wireless debugging instead of Network debugging, so built-in home-screen switching needs `adb tcpip 5555` from a PC (lasts until the TV reboots) or `use-vesper-home` / `use-original-home`. Updated the on-screen hints to match (**Uninstall Vesper** doesn't need ADB).
- **HDMI input picker:** TVs with multiple HDMI ports now show a numbered picker (skipping hidden inputs); single-HDMI TVs still switch directly.
- **Continue watching access:** When Android stops showing the permission prompt, the setup checklist now offers to open Vesper's **App info** (and explains the limit on Fire TV).
- **Polish & Poland ([#2](https://github.com/KC900/vesper-home/issues/2)):** Added **Polski** under Content language and **Poland** under Content region.
- **What's new card:** Unchanged from 1.5.0.

---

## v1.5.0

*11 December 2026*

Stremio-compatible add-ons for Live TV and Watchlist, custom wallpapers, Android icon packs, hideable Live TV, an 8-app dock, Indian content languages, wider trailer support, and lower memory use on Fire TV Sticks.

### Stremio-compatible add-ons

- **Phone setup:** Paste up to 6 `manifest.json` links (TV-wide) under **Phone setup (QR) → Add-ons** without installing Stremio. Stream-only add-ons and unconfigured `/configure` links are rejected with a clear reason.
- **Live TV add-ons:** Channel lists appear under **My add-ons** in the TV guide with categories, favourites, zapping, previews, and EPG where supported. Stream links fetch on tune and cache for up to 10 minutes.
- **Watchlist lists:** Pick up to 3 movie/series lists per profile under **Settings → Spotlight & For you → Lists from add-ons** (up to 30 items each), cycling on the Watchlist shelf alongside Watchlist and For you.
- **Privacy & accuracy:** Add-on URLs stay private on the TV (never logged, hidden after saving, excluded from backups unless secrets are included), private poster links aren't stored in Watchlists, large series catalogs skip episode arrays on list loads, and titles with IMDb IDs resolve on TMDB by ID.

### Home, look & performance

- **Hide Live TV:** Turn off **Settings → Live TV → Live TV on Home** (or hold OK on the tile → **Hide from Home**).
- **Custom wallpapers:** Upload up to 20 images via **Phone setup (QR) → Wallpapers** (cropped 16:9, EXIF stripped; shared across TV, excluded from backups) and pick **Backdrop → Your wallpapers**. Rotates every 30 minutes and feeds artwork tinting and Ambient.
- **What's new card:** Shown once on Home after updates (and reopenable in **Settings → Backup & updates → What's new**).
- **8-app dock & 4-row Classic fix:** Increased dock capacity from 6 to 8 apps; tightened spacing in 4-row Classic so the Spotlight title never overlaps the clock.
- **Icon packs:** Apply ADW/Nova/GO/Apex icon packs under **Settings → Apps & sources → Icon pack** (phone-uploaded icons keep priority).
- **Low-memory TVs (Fire TV Sticks):** Releases backdrop/poster bitmaps while another app is in front, caps the image cache (up to 24 MB on 1–1.5 GB devices and up to 32 MB on 2 GB, lower when the app heap requires it), and dials back Atmosphere particle rate when scrolling or dropping frames.

### Trailers, languages & playback

- **Trailers:** Added support for YouTube for Fire TV, TizenTube Cobalt, and all SmartTube builds, with a clear message if no compatible app is installed.
- **Indian content languages:** Added Hindi, Bengali, Tamil, Telugu, Malayalam, Kannada, and Marathi under **Content language** (filters Indian rows when Content region is India).
- **Continue watching & Details:** Keeps Nuvio titles with percentage-only synced progress (e.g. *40% watched*) and labels queued episodes as **Play next episode**; resolves Nuvio items by IMDb/TMDB ID; keeps Stremio opens strictly in Stremio; adds regional age ratings in Details; starts Live TV channels on the last working stream link.

### Fixes

- **Google TV & Shield Home screen:** Fixed Home screen switching, restricted-setting unlocking, status labels, and **Uninstall Vesper** permission/restore checks.
- **Home, Settings & UI:** Remembers last opened Settings page; fixed Back focus after What's new; reset focus to Spotlight after switching profiles; fixed long menu clipping; improved Settings switch contrast; restored **Backdrop** / **Your wallpapers** focus under Look & theme; fixed service page fallback backdrops, keyboard typing when Voice is focused in Search, remake year labels on *‹ Back to*, and duplicate start times in the TV guide.
- **Watchlist & catalogs:** Serialized Watchlist writes with **Saving…** / **Removing…** states so concurrent saves don't overwrite each other or cross profiles; distinguishes remakes by ID/type/year; strips private image URLs on save; fetches wide backdrops for IMDb add-on titles; measures catalog memory limits in UTF-8 bytes; hardened restore validation.
- **Live TV:** Fixed black previews after a hung stream, added a 15-second timeout before trying the next stream link, and released old players off the main thread to avoid freezes when backing out during buffering.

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
- **Floating Liquid Glass two-panel layout:** left category rail updates the right detail pane live as you arrow up and down, without drilling in and out of nested sub-pages. Press **Right** (or OK) to edit a section, and **Left** (or Back) to hop back to categories.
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
