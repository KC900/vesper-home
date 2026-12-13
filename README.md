<div align="center">

<img src="screenshots/v6-spotlight.webp" alt="The Spotlight fills Home with film artwork above a small dock of apps" width="100%">

<br>

# Vesper Home

A calm, cinematic home screen for Android TV.<br>
Full-screen film art, a small dock for your own apps, and nothing sponsored.<br>
No Vesper account, no ads, no tracking.

<br>

[**Download Vesper Home**](https://github.com/KC900/vesper-home/releases/latest) &nbsp;·&nbsp; Downloader&nbsp;**4975548**

<sub>[Watch a minute of Vesper](https://raw.githubusercontent.com/KC900/vesper-home/main/screenshots/vesper-1.6.0.mp4) (15 MB) &nbsp;·&nbsp; [Set up your TV](#install) &nbsp;·&nbsp; [What’s new](CHANGELOG.md)</sub>

</div>

<br>

Vesper is an independent launcher for Android TV 8+, Google TV and NVIDIA Shield. Pin the apps you already use. Browse films here and open them in [Nuvio](https://nuvio.tv) or Stremio with your own sources.

You’ll need a free [TMDB API key](https://www.themoviedb.org/settings/api) for the film artwork and details. [How to add it](#install) &nbsp;·&nbsp; [What stays on your TV](docs/help-and-privacy.md#privacy)

<br>

<p align="center">
  <img src="screenshots/v6-browse.jpg" alt="The focus ring rests on Dune: Part Two at the end of the Watchlist. The film fills the background." width="100%">
  <br>
  <b>Browse, and the whole screen follows.</b><br>
  <sub>Press Down from the dock. Pause on Dune: Part Two and its artwork fills the screen.</sub>
</p>

<br>

<p align="center">
  <img src="screenshots/v6-details.jpg" alt="Details for Dune: Part Two, with its cast, More from Dune and More like this" width="100%">
  <br>
  <b>From one film to the next.</b><br>
  <sub>Watch the trailer, follow an actor into another film or find the rest of the collection.</sub>
</p>

<br>

<a id="install"></a>
## Set up your TV

For Android TV 8 or later, including Google TV and NVIDIA Shield. You can try Vesper as an app before changing what the Home button does.

<a id="on-the-tv-recommended"></a>

1. On your TV, enter **`4975548`** in **Downloader by AFTVnews** and install (or download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest)).
2. Open **Vesper Home** and choose **Open setup checklist**. Add a free [TMDB API key](https://www.themoviedb.org/settings/api) by scanning the QR code with a phone on the same Wi-Fi — or press **Type TMDB key on TV**, or [set up from a computer](docs/help-and-privacy.md#install-from-a-computer).
3. Choose whether to set Vesper as your **Default home app**, switch on **Vesper Home button** in Accessibility, and allow **Continue watching access**. You can return to the checklist any time under **Settings → Apps & sources → Setup checklist**.

**Google TV** (Android 13+) may need a computer once to allow the Home button (*restricted setting*). On **stock Fire TV**, open Vesper as an app from **Your Apps & Channels** — the Home button still opens Amazon’s screen. [Device help and recovery](docs/help-and-privacy.md#troubleshooting)

**Going back?** On Google TV or Android TV with Google’s launcher, start with **Settings → Device & storage → Uninstall Vesper**. On stock Fire TV, remove Vesper from the TV’s app settings.

<br>

<details>
<summary><b>Can I keep my apps?</b></summary>

<br>

Yes — pin your sports, music or VPN app straight onto the Cinema Dock (up to 8 apps). Open **All apps**, hold OK on any app and choose **Pin to Cinema Dock**. You can also reorder dock icons or hide apps you don’t use.

</details>

<details>
<summary><b>Which players work?</b></summary>

<br>

Vesper is a separate launcher and works independently of Nuvio: it handles Home and discovery, while playback stays in your apps with your own sources and subscriptions. A streaming catalogue here helps you browse, without including a subscription or supplying films.

- **Opening titles:** **Nuvio** (including Nuvio Arc, KE, One and Enhanced) and **Stremio** can open films and series directly from Details.
- **Continue watching:** reads what apps share through Android TV’s Watch Next. Compatible **Nuvio** and **Jellyfin** apps (Wholphin, Moonfin, Zerk Play) can share progress. **Stremio** opens titles from Vesper without sharing Continue watching (as of version 1.14). Other apps such as Plex or Kodi can be pinned to your dock, without built-in library integration.

</details>

<details>
<summary><b>What about the Shield remote?</b></summary>

<br>

With **Vesper Home button** on in Accessibility (it never reads the screen), single-press Home opens Vesper, double-press opens recent apps and hold opens All apps.

The optional **Disable Netflix button** switch (**Settings → Device & storage**) **also disables the Netflix app** while it is on (your sign-in stays, and switching it off brings Netflix back). Leave it off if you still watch Netflix.

</details>

<details>
<summary><b>What does each person get?</b></summary>

<br>

Add household profiles under **Settings → Profiles** and switch from the avatar beside Search (or let Vesper ask when the TV wakes). Each person gets their own Watchlist, on-device **For you** recommendations, Continue watching, Live TV favourites, theme, atmosphere and content language. Vesper profiles are separate from profiles inside your player app.

<p align="center">
  <img src="screenshots/v5-profiles.png" alt="Who's watching? profile picker on Vesper Home" width="100%">
</p>

</details>

<details>
<summary><b>What can I change?</b></summary>

<br>

Choose from eight glass themes (optionally tinted by artwork), upload up to 20 of your own wallpapers from your phone, apply an Android icon pack, switch off the gliding ring and drifting backdrop with **Reduced motion** (per profile), hide optional Live TV, or jump straight to any setting with **Search settings** by voice or keyboard.

[Full feature guide](docs/features.md) &nbsp;·&nbsp; [Live TV and add-ons](docs/features.md#live-tv-optional)

</details>

<a id="updating"></a>
<details>
<summary><b>How do I update or go back?</b></summary>

<br>

- **From v1.6.0 onwards**, with **Check for updates** on, Vesper checks at most once a day. Home offers each new version once. Choose **Install now** (Android asks you to confirm installation), or come back to it in Settings.
- **Manual updates from v1.4.0 onwards:** **Settings → Backup & updates → About & updates → Install now**.
- **On v1.3.3:** **Settings → Device & Live TV → About → Install now**.
- **Earlier versions:** enter **`4975548`** in Downloader. Your settings stay either way.
- **Going back:** on Google TV or Android TV with Google’s launcher, start with **Settings → Device & storage → Uninstall Vesper**. On stock Fire TV or other TVs, see [full update and recovery instructions](docs/help-and-privacy.md#updating-and-going-back).

</details>

<br>

<p align="center">
  <img src="screenshots/v6-ambient-godfather.jpg" alt="In Ambient mode, the controls fade away. The Godfather fills the screen, with the time and weather in the corner." width="100%">
  <br>
  <b>Leave the remote on the sofa.</b><br>
  <sub>With Ambient on, the controls fade away. The picture stays, with the time and weather.</sub>
</p>

<br>

---

<p align="center">
  <a id="what-you-get"></a><a href="docs/features.md">Features</a> &nbsp;·&nbsp;
  <a id="more-to-see"></a><a href="docs/features.md#more-screens">More screens</a> &nbsp;·&nbsp;
  <a id="live-tv-optional"></a><a href="docs/features.md#live-tv-optional">Live TV</a> &nbsp;·&nbsp;
  <a id="privacy"></a><a href="docs/help-and-privacy.md#privacy">Privacy</a> &nbsp;·&nbsp;
  <a id="troubleshooting"></a><a href="docs/help-and-privacy.md#troubleshooting">Troubleshooting</a><br>
  <a id="mac-toolkit"></a><a href="docs/build-and-tools.md#mac-toolkit">Mac &amp; Windows tools</a> &nbsp;·&nbsp;
  <a id="build-and-test"></a><a href="docs/build-and-tools.md#build-and-test">Build &amp; test</a> &nbsp;·&nbsp;
  <a href="CHANGELOG.md">Changelog</a> &nbsp;·&nbsp;
  <a id="credits-and-licence"></a><a href="docs/help-and-privacy.md#credits-and-licence">Credits</a> &nbsp;·&nbsp;
  <a href="LICENSE">MIT licence</a>
</p>

<p align="center">
  <sub>Vesper started as a fork of <a href="https://github.com/jyotiprakash101/horizon-home-kit">Horizon Home Kit</a>. This product uses the <a href="https://www.themoviedb.org">TMDB</a> API but is not endorsed or certified by TMDB. Vesper hosts no video: it shows metadata from keys you provide and opens apps already on your TV.</sub>
</p>
