# Vesper Home · Build and computer tools

Mac and Windows ADB scripts, building from source, regression checks and signing. Return to the [README](../README.md), or see [Features and Live TV](features.md) and [Help and privacy](help-and-privacy.md).

## Mac toolkit

Double-click any of these in [`mac/`](../mac/). Scripts that change device settings back up the old values to `windows/backup/` first, and every tweak has an undo script. If your router gives the TV a new address, the scripts find it over mDNS and tell you.

| Script | What it does | Undo |
|---|---|---|
| `install-vesper` | Back up Home and accessibility settings, install a release APK, set up Vesper | `use-original-home`, `uninstall-vesper` |
| `build-and-install` | Build from source, then run `install-vesper` | `use-original-home`, `uninstall-vesper` |
| `vesper-rollback` | Roll back to an earlier Vesper commit, keeping your settings | run again with a newer ref |
| `use-vesper-home` / `use-original-home` | Switch Home and the Home button between Vesper and stock Google TV | each other |
| `restart-vesper` | Restart Vesper and return to Home | |
| `health-check` | Read-only check of Home, the Home-button service, Nuvio, DNS, storage and keys | |
| `weekly-check-on` | Run `health-check` every Sunday; notify only if something’s off | `weekly-check-off` |
| `ad-block-on` | Encrypted NextDNS across the TV | `ad-block-off` |
| `apps-off` | Disable the apps in `unused-apps.txt` (their data stays) | `apps-on` |
| `netflix-off` | Disable Netflix so the remote button stays quiet (**also disables the Netflix app**) | `netflix-on` |
| `speed-up` | 0.5× animations, Google TV recommendations off | `undo-speed-up` |
| `free-up-space` | Clear every app’s cache (sign-ins and settings stay) | |
| `picture-sound-check` | Read-only report of display and audio output | |
| `screenshot-tv` | Save a TV screenshot to your Desktop | |
| `type-on-tv` | Type text from your Mac into the focused field on the TV | |
| `reboot-shield` | Restart the Shield | |

[`windows/`](../windows/) has matching `.bat` scripts: `install-vesper`, `update-vesper`, `use-vesper-home`, `use-original-home`, `uninstall-vesper`, `ad-block-on/off`, `speed-up/undo-speed-up`, plus XGIMI power scripts.

## Build and test

There is no Gradle. `launcher/build.sh` compiles with JDK 17 and the Android SDK (`build-tools;34.0.0` and `platforms;android-30`) in a few seconds:

```bash
launcher/build.sh   # → launcher/build/VesperHome.apk
```

GitHub Actions runs the checks for pushes and pull requests that touch `launcher/**` or the build workflow itself. You can also start the workflow manually. To build and run every check yourself, as the workflow does (Python 3.8 or newer for the text checks):

```bash
launcher/check.sh   # build.sh, then the regression checks in launcher/tests
```

**Translations** live in `launcher/translations/values-*/strings.xml`, next to the English in `launcher/res/values/strings.xml`. `build.sh` runs `launcher/strings_check.py`: when an English text changes, the build stops until all seven languages have it again. The terms each language keeps are in `launcher/translations/GLOSSARY.md`.

## Signing

- **Local builds and forks** are signed with `launcher/local.keystore`, created automatically and not committed. If you installed a release APK, uninstall it once before installing your own build.
- **Official releases** are signed with a private release key kept outside the repo (`launcher/make-release-key.sh` → `~/.config/vesper-kit/signing/`). CI gets it from the `VESPER_RELEASE_KEYSTORE` and `VESPER_RELEASE_PASS` secrets.
- **Coming from Horizon Home?** Vesper is `com.vesper.home`, so it installs next to Horizon with fresh settings. Uninstall Horizon afterwards so the two don’t fight over the Home button.
