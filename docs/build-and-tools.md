# Vesper Home · Build & computer tools

Mac and Windows ADB scripts, building from source, regression checks, and APK signing. Back to the [README](../README.md), or see [Features & Live TV](features.md) and [Help & privacy](help-and-privacy.md).

## Mac toolkit

Double-click a `.command` file in [`mac/`](../mac/). Scripts that change TV settings back up your previous values to `windows/backup/` first, and every tweak has a matching undo script. If the saved TV address stops answering, the scripts fall back to looking it up over mDNS.

| Script | What it does | Undo |
|---|---|---|
| `install-vesper` | Back up Home and accessibility settings, install a release APK, set up Vesper | `use-original-home`, `uninstall-vesper` |
| `build-and-install` | Build from source, then run `install-vesper` | `use-original-home`, `uninstall-vesper` |
| `vesper-rollback` | Roll back to an earlier Vesper commit while keeping settings | run again with a newer ref |
| `use-vesper-home` / `use-original-home` | Switch Home and the Home button between Vesper and stock Google TV | each other |
| `restart-vesper` | Restart Vesper and return to Home | |
| `health-check` | Read-only check of Home, Home-button service, Nuvio, DNS, storage, and keys | |
| `weekly-check-on` | Run `health-check` every Sunday (notifies only if something is off) | `weekly-check-off` |
| `ad-block-on` | Enable encrypted NextDNS across the TV | `ad-block-off` |
| `apps-off` | Disable apps listed in `unused-apps.txt` (app data stays intact) | `apps-on` |
| `netflix-off` | Disable the Netflix remote button (**also disables the Netflix app**) | `netflix-on` |
| `speed-up` | Set 0.5× animations and turn off Google TV recommendations | `undo-speed-up` |
| `free-up-space` | Clear app caches (sign-ins and settings stay intact) | |
| `picture-sound-check` | Read-only report of display and audio output | |
| `screenshot-tv` | Save a TV screenshot to your Desktop | |
| `type-on-tv` | Type text from your Mac into the focused field on the TV | |
| `reboot-shield` | Restart the Shield | |

[`windows/`](../windows/) has matching `.bat` scripts (`install-vesper`, `update-vesper`, `use-vesper-home`, `use-original-home`, `uninstall-vesper`, `ad-block-on/off`, `speed-up/undo-speed-up`, plus XGIMI power scripts).

## Build and test

No Gradle required. `launcher/build.sh` compiles directly with JDK 17 and the Android SDK (`build-tools;34.0.0` and `platforms;android-30`) in a few seconds:

```bash
launcher/build.sh   # → launcher/build/VesperHome.apk
```

GitHub Actions runs automatically on pushes and PRs touching `launcher/**` or the workflow file (and can be triggered manually). To build and run all checks locally (needs Python 3.8+ for string checks):

```bash
launcher/check.sh   # runs build.sh + regression tests in launcher/tests
```

**Translations** live in `launcher/translations/values-*/strings.xml` alongside English in `launcher/res/values/strings.xml`. `build.sh` runs `launcher/strings_check.py` so any changed English string fails the build until all seven languages are updated. Terms kept unchanged per language are listed in `launcher/translations/GLOSSARY.md`.

## Signing

- **Local builds & forks:** Signed automatically with `launcher/local.keystore` (git-ignored). If you currently have an official release APK installed, uninstall it once before installing a locally signed build.
- **Official releases:** Signed with a private release key outside the repo (`launcher/make-release-key.sh` → `~/.config/vesper-kit/signing/`). CI reads `VESPER_RELEASE_KEYSTORE` and `VESPER_RELEASE_PASS` from secrets.
- **Upgrading from Horizon Home:** Vesper uses `com.vesper.home`, so it installs side-by-side with fresh settings. Uninstall Horizon afterwards so the two don't fight over the Home button.
