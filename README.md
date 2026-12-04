# Watch Battery widget

A 1x1 home-screen widget (works with Nova Launcher) showing your Galaxy Watch's battery as a semicircle gauge,
with the percentage inside and a bolt next to a small watch icon while it charges.

- `wear/`  – watch app. Reads its battery and sends it to the phone over the Wear Data Layer.
- `phone/` – phone app. Receives the reading, draws the widget bitmap, schedules refreshes, settings screen.
- `shared/` – the tiny message protocol, compiled into both.

## How it updates
1. Phone: WorkManager job every N minutes (15 min minimum, set in the app) sends the watch a "send battery" message.
2. Watch: wakes, writes the battery to a DataItem; the phone's listener service redraws the widget.
3. Watch also pushes on its own every ~15 min, and immediately when charging starts or stops.
4. Tapping the widget refreshes it. The gauge dims if the last reading is old (3x the interval, min 1 h).

## Build and install
Phone and watch apps share the application id `com.rrrrobert.watchbattery` and must be signed with the same key
(the default debug key is fine if you build both on the same computer).

    ./gradlew :phone:installDebug     # phone connected by USB / wireless debugging
    ./gradlew :wear:installDebug      # watch connected via adb (adb connect <watch-ip>:<port>)

With more than one device attached, pick one: `ANDROID_SERIAL=<serial> ./gradlew :wear:installDebug`
(or just open the folder in Android Studio and run each module on its device).

Then: open the watch app once, open the phone app, add the "Watch battery" widget from Nova's widget list.
On the phone set the app's battery usage to Unrestricted so refreshes aren't delayed.

## Building on GitHub
The workflow in `.github/workflows/build.yml` builds both APKs on every push to `main`
(Actions tab, then the run, then the `WatchBattery-APKs` artifact). Pushing a tag like `v1.0` also attaches the
APKs to a GitHub Release, which is the easiest way to download them on your phone.
To keep every build signed with the same key, add repo secrets `KEYSTORE_B64` (base64 of the keystore),
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`. Without them it falls back to the default debug key.

## License
MIT, see [LICENSE](LICENSE).
