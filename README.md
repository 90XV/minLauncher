# minLauncher

A minimal, text-only Android launcher built to make a modern phone feel a bit more like a dumbphone.

No app icons, no widgets, no notification dots, and no internet access. Just one screen with four things on it:

```text
14:32
Fri, Dec 11

TODAY                               + Add
[ ] 09:30 Call dentist
[ ] Buy groceries

MOST USED
Messages            Camera
Phone               Maps
Notes               Music
Browser             Settings
------------------------------------------
Search apps...
Calculator
Calendar
Camera
...
```

## What's on the home screen

- **Clock & date** at the top. Tapping the clock opens your alarms; tapping the date opens your calendar.
- **Today's reminders** right underneath. You can add quick local tasks directly on the home screen (with an optional `HH:MM` time), check them off, or optionally pull in today's events from your Android calendar. Completed local tasks from previous days clear automatically.
- **8 most used apps** in a 2x4 grid. By default this runs in hybrid mode: slots you manually pin stay put, and empty slots auto-fill from Android's Usage Stats (if granted) or your launch counts inside the launcher. You can also switch to manual-only mode in settings.
- **Scrollable text app list** at the bottom with fuzzy search (supporting abbreviations like `ig` or `fb`, acronyms, and keyboard Go to launch the top match) and an A-Z scrubber along the right edge. Long-press any app to pin it to the top 8, hide it, open App Info, or uninstall it.

Tap the small gear icon in the top-right corner to switch between **OLED Dark**, **E-ink Light**, or **System** themes, manage hidden apps, enable swipe-page add-ons, or set minLauncher as your default home app.

## Add-ons

By default, swiping left or right on the home screen does nothing. In **Settings -> Add-ons**, you can enable built-in pages on either the left or right swipe slot:

- **Book Reader**: Opens local `.pdf` or `.epub` files via Android's file picker, supports pinch/double-tap zoom on PDFs, matches your current launcher theme (including inverted dark mode for PDFs), and remembers the exact page/chapter and scroll position so your book is ready whenever you swipe over.

## Permissions & privacy

minLauncher does not request `INTERNET` permission. Everything stays on your device, and Android cloud backup / device transfer is disabled for the app's data.

- `QUERY_ALL_PACKAGES`: Needed on Android 11+ to list your installed apps.
- `PACKAGE_USAGE_STATS` (optional): Only used if you grant Usage Access in Android Settings so the top 8 slots can auto-populate from system-wide app usage.
- `READ_CALENDAR` (optional): Only requested if you turn on calendar sync under Today's Reminders. Read-only.

See [SECURITY.md](SECURITY.md) for details or to report an issue.

## Building

Requires Android SDK (API 35) and JDK 17.

```bash
git clone https://github.com/90xv/minLauncher.git
cd minLauncher
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. To install it over USB:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

To run the unit tests and lint checks:

```bash
./gradlew testDebugUnitTest lintDebug
```

## License

MIT — see [LICENSE](LICENSE).
