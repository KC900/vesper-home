<div align="center">

<picture>
  <source type="image/avif" srcset="screenshots/vesper-home-two-minutes.avif">
  <img src="screenshots/v6-spotlight.webp" alt="Two minutes of Vesper Home: full-screen movie artwork above a small app dock, shelves with posters and Live TV" width="100%">
</picture>

<br>

# Vesper Home

A home screen that fills your TV with film art.<br>
For Android TV, Google TV and NVIDIA Shield, and also [on Fire TV](#what-works-on-each-tv). No ads, no tracking, no Vesper account.

<br>

[**Download latest APK**](https://github.com/KC900/vesper-home/releases/latest) &nbsp;·&nbsp; Downloader code: **`4975548`**

<sub>[Install](#install) &nbsp;·&nbsp; [Your TV](#what-works-on-each-tv) &nbsp;·&nbsp; [Guides](#guides) &nbsp;·&nbsp; [Changelog](CHANGELOG.md)</sub>

</div>

<br>

One title fills the screen and your apps sit in a small dock below it. Press **OK** on a film to read about it, then open it in [Nuvio](https://nuvio.tv), Stremio or [VesperTV](https://github.com/NoXqc/VesperTV) with your own sources. Your Nuvio collections can each have a shelf on Home. If your player shares progress, Continue watching picks up where you left off. Vesper hosts no video itself.

You can try it as a normal app first, before you replace your TV's Home screen. The menus come in English, Dutch, French, German, Italian, Spanish, Portuguese (Brazil) and Polish.

<br>

<p align="center">
  <img src="screenshots/v8-browse.jpg" alt="Watchlist shelf at the bottom of Home with Dune: Part Two in focus and its backdrop behind it" width="100%">
  <br>
  <sub><b>Press Down for a shelf.</b> The whole screen follows the title you're on.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-details.jpg" alt="Details page for Dune: Part Two showing cast, More from Dune and More like this" width="100%">
  <br>
  <sub><b>Press OK for its page.</b> Pick an actor or the director to see what else they made.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-ambient-godfather.jpg" alt="Ambient mode showing La La Land full screen with the film's logo, and the time and weather in the corner" width="100%">
  <br>
  <sub><b>Press nothing and the buttons fade away.</b> The film stays, with the clock and the weather. This is Ambient. It's off until you pick a time in Settings.</sub>
</p>

<br>

<a id="install--setup"></a>
<a id="set-up-your-tv"></a>
<a id="on-the-tv-recommended"></a>
## Install

You need Android 8 or newer, or a Fire TV with Fire OS 7 or newer. The newest Fire TV sticks run Vega OS and can't install Vesper: the 4K Select, the 2026 Stick HD and the 2026 Stick 4K (3rd generation).

1. On your TV, enter **`4975548`** in **Downloader by AFTVnews**, or get `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest). If the TV blocks Downloader, allow it under **Install unknown apps** in the TV's settings.
2. Open **Vesper Home** and pick **Open setup checklist**. Scan the QR code with a phone on the same Wi-Fi to add a free [TMDB API key](https://www.themoviedb.org/settings/api), or type it on the TV. Most of the film art needs it.
3. When you like it, set Vesper as your **Default home app** and turn on **Vesper Home button** in the same checklist. On Android 13 and newer, first [unlock that button with your phone](docs/help-and-privacy.md#unlock-the-home-button-with-your-phone): the TV needs **Wireless debugging** and the same Wi-Fi as your phone. On a Fire TV, skip this step and open Vesper like any other app, or see [Fire TV with a computer](docs/help-and-privacy.md#fire-tv-with-a-computer) if you want the Home button too.

To go back on a TV with Google's launcher, use **Settings → Device & remote → Uninstall Vesper**, so your old home screen comes back. On another Android TV, choose another home app first, then uninstall Vesper. On a Fire TV, uninstall it like any app. [More about going back](docs/help-and-privacy.md#updating-and-going-back).

<a id="what-works-on-each-tv"></a>
## What works on your TV

| | Android TV, Google TV, Shield | Fire TV |
|---|---|---|
| Film art, search, Live TV, profiles | Yes | Yes, as an app |
| The Home button opens Vesper | Yes. [Android 13+ setup](docs/help-and-privacy.md#unlock-the-home-button-with-your-phone) | Only after [a setup with a computer](docs/help-and-privacy.md#fire-tv-with-a-computer) |
| Remote buttons with a job | Yes, with **Vesper Home button** on | Only after [a setup with a computer](docs/help-and-privacy.md#fire-tv-with-a-computer) |
| Ambient as the TV's screensaver | Yes. On Google TV, it [needs Network debugging or ADB](docs/features.md#ambient-sleep-timer-and-bedtime) | Only after [a setup with a computer](docs/help-and-privacy.md#vespers-ambient-as-its-screensaver), tried on one model. Without it, **Back** on Home can start Ambient |

## Guides

| I want to… | Read |
|---|---|
| Get through the first steps | [First steps on the TV](docs/help-and-privacy.md#first-steps-on-the-tv) |
| <a id="live-tv-optional"></a><a id="live-tv-lists--look"></a><a id="make-it-yours"></a>Watch Live TV, or add a playlist or add-on | [Live TV](docs/features.md#live-tv-optional) |
| Change the look, size or wallpaper | [Look and feel](docs/features.md#look-and-feel) |
| <a id="what-you-get"></a>Set up Spotlight, Continue watching or the Watchlist | [Home](docs/features.md#home) |
| Put my Nuvio collections on Home | [Nuvio collections](docs/features.md#nuvio-collections) |
| <a id="movie-night"></a><a id="discovery-playback--sleep-timer"></a>Choose a player | [Choose a player](docs/features.md#choose-a-player) |
| <a id="with-vespertv"></a>Use it with VesperTV | [VesperTV](docs/features.md#vespertv) |
| Set Ambient, a sleep timer or Bedtime | [Ambient, sleep timer and Bedtime](docs/features.md#ambient-sleep-timer-and-bedtime) |
| Add profiles or make a backup | [Profiles and backups](docs/features.md#profiles-and-backups-optional) |
| <a id="apps-and-tv-controls"></a><a id="apps--tv-controls"></a>Give a remote button a job | [Remote and Shield controls](docs/features.md#nvidia-shield-controls) |
| <a id="updating"></a>Update, or go back to my old home screen | [Updating and going back](docs/help-and-privacy.md#updating-and-going-back) |
| <a id="troubleshooting"></a>Fix something | [Troubleshooting](docs/help-and-privacy.md#troubleshooting) |
| <a id="privacy"></a>Know what Vesper connects to | [Privacy](docs/help-and-privacy.md#privacy) |

<br>

---

<p align="center">
  <a id="more-to-see"></a><a href="docs/features.md#more-screens">More screens</a> &nbsp;·&nbsp;
  <a id="mac-toolkit"></a><a href="docs/build-and-tools.md#mac-toolkit">Mac &amp; Windows tools</a> &nbsp;·&nbsp;
  <a id="build-and-test"></a><a href="docs/build-and-tools.md#build-and-test">Build &amp; test</a> &nbsp;·&nbsp;
  <a id="credits-and-licence"></a><a href="docs/help-and-privacy.md#credits-and-licence">Credits</a> &nbsp;·&nbsp;
  <a href="LICENSE">GPL-3.0 licence</a>
</p>

<p align="center">
  <sub>Vesper started as a fork of <a href="https://github.com/jyotiprakash101/horizon-home-kit">Horizon Home Kit</a>, and parts of it (like its themes) are based on <a href="https://github.com/trbrnt/Veil">Veil</a>. This product uses the <a href="https://www.themoviedb.org">TMDB</a> API but is not endorsed or certified by TMDB.</sub>
</p>

<p align="center">
  <sub>The film at the top shows Live TV with edited clips from <a href="https://commons.wikimedia.org/wiki/File:Spring_-_Blender_Open_Movie.webm">Spring</a> (<a href="https://creativecommons.org/licenses/by/4.0/">CC BY 4.0</a>), <a href="https://mango.blender.org/about/">Tears of Steel</a> and <a href="https://peach.blender.org/about/">Big Buck Bunny</a> (<a href="https://creativecommons.org/licenses/by/3.0/">CC BY 3.0</a>), © Blender Foundation. Big Buck Bunny © 2008, <a href="https://www.bigbuckbunny.org/">www.bigbuckbunny.org</a>. Sample channels; the previews were rebuilt from TV screenshots and the waits shortened.</sub>
</p>
