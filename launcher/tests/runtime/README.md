# Native refresh and animation checks

This separate instrumentation APK exercises the installed launcher on an Android TV device. It has no launcher icon or exported app activity. Build and install the launcher from the same source revision first; both APKs must use the same signing certificate. `build.sh` signs the harness with `launcher/sign.sh`, so it gets the same key as the launcher you build on this machine.

Build the harness from the repository root:

```sh
bash launcher/tests/runtime/build.sh
```

The script only builds and verifies `/tmp/vesper-runtime-tests/VesperRuntimeTests.apk`; it never contacts a device. `ANDROID_HOME`, `JAVA_HOME`, `BUILD_TOOLS` and `RUNTIME_TEST_BUILD_DIR` can override its local defaults.

With the intended device already selected through ADB, run:

```sh
adb install -r /tmp/vesper-runtime-tests/VesperRuntimeTests.apk
adb shell am instrument -w com.vesper.home.runtime.tests/.RefreshRuntimeInstrumentation
```

Do not navigate manually while checks run. The harness opens Home and Settings, temporarily injects cloned/synthetic lists into the real refresh callbacks, and checks:

- Continue watching keeps the third focused program and a nonzero scroll offset after a refresh.
- Reordering keeps the same program visible; removal chooses its nearest remaining neighbor.
- Further remote input cancels pending focus restoration; an empty row moves focus to another visible shelf.
- More info opens the title currently rendered before and after carousel fades, list reordering and removal.
- A delayed previous-title logo callback cannot replace the current title's logo.
- Rapid remote navigation and interrupted shelf animations reach visible resting states.
- Settings has a visible control focused on entry and returns to Home with visible focus.
- Settings help stays fixed as focus moves; appearance, sources and device pages restore their entry focus on Back.

The test holds background API tasks while fixtures are active, restores original in-memory data in cleanup, and releases the workers. It does not change preferences, TV-provider rows, watch history or the watchlist. A temporary bitmap cache file is deleted during cleanup. Reflection stays inside this separate test package; production exposes no debug receiver or test activity.

After recording results, remove the harness and restart the launcher so its normal process and refresh tasks start cleanly:

```sh
adb uninstall com.vesper.home.runtime.tests
adb shell am force-stop com.vesper.home
bash mac/use-vesper-home.command
```

The last step matters: stopping the launcher (here, and when `am instrument` starts and finishes) also switches off its Home-button accessibility service, so the remote's Home button stops opening Vesper until `mac/use-vesper-home.command` turns it back on and returns to Home.

Results include a pass/fail line per group, assertion count and failure count. These assertions verify native state transitions and focus behavior; visual smoothness and reading comfort still benefit from looking at the TV.
