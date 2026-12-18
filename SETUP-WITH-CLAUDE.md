# Setup runbook for Claude

> **Human:** give Claude this whole repository (or its link) and say
> *"Set up Vesper Home Kit on my TV using SETUP-WITH-CLAUDE.md."*
> Claude works with access to your PC (the Claude desktop app with your folder connected, or Claude Code).
> It will ask you for the few things only you can provide (keys, logins, a button press on the TV).

---

## Rules for Claude

1. **Ask before every change to the TV**, say what it does and how to undo it. Every setup/tweak script backs up the original values into `windows/backup/` before modifying settings (and preserves any other accessibility services); the matching undo script restores them.
2. **Keys stay private.** Put the user's keys only into `~/.config/vesper-kit/config.env` (Mac) or `windows/config.bat` (Windows) — and in addon links they paste into their own Nuvio account. Never commit them, never paste them into chat summaries, never put them in screenshots or in this repo.
3. Never type passwords or verification codes for the user; ask them to do it.
4. Do one part at a time and check it worked (a TV screenshot via `mac/screenshot-tv.command` or `adb exec-out screencap -p`) before moving on.
5. Use `mac/*.command` on macOS, `windows/*.bat` on Windows, and the equivalent `adb` commands directly on Linux.

## 0. Ask first

Ask the user, in one message:
- What TV device? (NVIDIA Shield TV / Android TV / Google TV / XGIMI projector / other). Android 8+ is needed for Vesper Home.
- What computer? (Mac / Windows / Linux)
- Which parts do they want?
  - **A. Vesper Home** — the ad-free home screen (with the Live TV guide)
  - **B. Live TV addon** for Nuvio / Stremio (their own free Cloudflare Worker)
  - **C. Nuvio setup** — the addon list and the Home layout
  - **D. Ad blocking** (NextDNS, optional)
  - **E. Speed tweaks** (shorter animations, Google TV recommendations off)
  - **F. Shield Netflix-button kill switch** (disables Netflix to silence the remote button; reversible) — Shield only
  - **G. XGIMI power button** (full shutdown so the logo shows on every start) — XGIMI only
- Their first name for the greeting (optional).

## 1. Connect to the TV (needed for A, D, E, F, G)

1. Tell the user how to enable network debugging on the TV:
   Settings → Device Preferences → About → click **Build** 7 times → back → Developer options → turn on **USB debugging** and **Network debugging** (on Google TV: Settings → System → About → Android TV OS build).
2. **Mac:** install ADB (`brew install --cask android-platform-tools`), then save `IP=<tv-ip>:5555` and keys in `~/.config/vesper-kit/config.env` (`mkdir -p ~/.config/vesper-kit`).
3. **Windows:** in the `windows` folder, run `get-adb.bat` (downloads Google's ADB), then `find-projector.bat` and `setup-config.bat` (or write `windows/config.bat` with only `@echo off` and `set "KEY=value"` lines — **no comment lines**, CRLF endings).
   - Android 11+ / Google TV devices (Mi Box S 2nd gen, Chromecast with Google TV): there is no Network debugging, only *Wireless debugging*. Run `adb pair <ip>:<pair-port>` (Mac) or `windows/pair-device.bat` (Windows). The port changes after reboots.
4. First connection: the TV shows **"Allow network debugging?"** — the user ticks *Always allow* and presses **Allow**.

## 2. Collect keys (only for the parts chosen)

| Key | Needed for | How the user gets it |
|---|---|---|
| TMDB API key (v3) | A — artwork, logos, details, search, service catalogs | https://www.themoviedb.org/settings/api (free) |
| NextDNS profile ID | D | https://my.nextdns.io → new profile → the 6-character ID |
| NextDNS API key | A — optional `health-check` stats on Mac | my.nextdns.io → Account → API |
| Cloudflare account | B | https://dash.cloudflare.com (free), user verifies their email |
| Nuvio account | B, C | they already have one |

Write them into `~/.config/vesper-kit/config.env` (Mac) or `windows/config.bat` (Windows) (`TMDB_KEY`, `NEXTDNS_ID`, `NEXTDNS_KEY`, `NAME`). Nothing else.

## 3. Live TV addon (B)

Follow `livetv-addon/README.md`:
1. In the user's browser: Cloudflare → Workers & Pages → Create → Hello World → name it → Deploy → Edit code → replace everything with `livetv-addon/worker-bundle.js` → Deploy.
2. Open `<worker-url>/configure`. Ask which countries/languages they want. If they chose A, tick **Add "Open TV Guide" link**.
3. Copy the addon link → add it in Nuvio (nuvio.tv → Account → Addons → Add Addon, or in the app).
4. Put the link without `/manifest.json` into `~/.config/vesper-kit/config.env` (Mac) or `windows/config.bat` (Windows) as `LIVETV=`.

## 4. Vesper Home (A)

1. Get `VesperHome.apk` from this repo's **Releases → latest** and drop it into `windows/` (or build from source with `launcher/build.sh`, which needs JDK 17 + Android SDK `build-tools;34.0.0` and `platforms;android-30`).
2. Run `mac/install-vesper.command` (Mac, no JDK/SDK needed) or `windows/install-vesper.bat` (Windows). Both validate and save backups of the current Home and accessibility settings in `windows/backup/`, install the APK, grant permissions, pass the keys via `ConfigReceiver`, set Vesper as Home, and add Vesper's Home-button service while keeping any other accessibility services intact.
   - To compile and install from source on Mac instead, run `mac/build-and-install.command`.
3. On the TV: if it asks **"Allow network debugging?"** again (Vesper uses local ADB for in-app device settings like Disable Netflix button, Storage cache clearing, and animation speed), the user allows it.
4. Check with a screenshot (`mac/screenshot-tv.command` or `adb exec-out screencap -p`). Undo any time: `mac/use-original-home.command` / `windows/use-original-home.bat` (or `uninstall-vesper`).

What the user gets is described in the README. The Live TV tile sits right in the floating Cinema Dock on Home.

## 5. Nuvio setup (C)

1. Walk through `nuvio/addons.md` with the user. For each addon with a configure page, open it in their browser, let them sign in or enter keys, and add the resulting link to their Nuvio account in that order. Skip what they don't want.
2. Home layout: in their browser at https://personalized.virtualpavi.com, recreate the collections in `nuvio/collections-template.json` (see `nuvio/README.md`), then **Push**. Ask before pushing: it replaces the collections currently in their Nuvio account.

## 6. Optional tweaks

- D (Ad blocking): `mac/ad-block-on.command` / `windows/ad-block-on.bat` (undo: `ad-block-off`)
- E (Speed tweaks): `mac/speed-up.command` / `windows/speed-up.bat` (undo: `undo-speed-up`)
- F (Shield Netflix button): `mac/netflix-off.command` (undo: `mac/netflix-on.command`) — or toggle in **Settings → Device & remote → Remote buttons** (note: disables the Netflix app while on)
- G (XGIMI power button): `windows/xgimi-power-full-off.bat` (undo: `windows/xgimi-power-standby.bat`)
- Mac health check: `mac/health-check.command` (read-only check of Home, accessibility service, Nuvio, DNS, storage, and keys)

## 7. Finish

Tell the user what was installed, where the undo scripts are, and that `windows/backup/` must be kept for the undo scripts to restore original values.
