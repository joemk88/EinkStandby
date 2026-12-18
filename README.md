<img src="icon.svg" width="96" alt="Eink Standby icon">

# Eink Standby

A customisable standby (sleep) screen for Bigme e-ink devices such as the **HiBreak Pro**.
It replaces Bigme's built-in standby app, **without root**.

Put any Android widgets on your sleep screen (clocks, weather, calendar and more), over a plain colour,
your own pictures, or whatever was last on screen. Notifications show up while the device sleeps, and the
screen can refresh on its own without turning on the front light or showing the PIN screen.

## Features

- **Any widgets:** clocks, weather (e.g. Weawow), calendars, KWGT and more. Drag and resize them in a
  full-screen **layout editor** that looks exactly like the standby screen.
- **Three modes**
  - **Blank background:** white, black, or any colour from a colour wheel (for colour e-ink devices).
  - **Picture:** a single picture or a carousel (change on every sleep, or every 1–240 minutes; fill or fit;
    shuffle). On each refresh the app checks whether the file has changed and only decodes it again if it
    has, so an image another app keeps rewriting (for example a KOReader screensaver plugin) always shows
    the latest version without wasting battery on one that hasn't changed.
  - **Transparent:** keeps whatever was on screen when it went to sleep, with an adjustable tint of the
    background colour laid over it.
- **Refresh while asleep:** every 1–60 minutes, using Bigme's own "wake-up only" mode: the front light stays
  off, touch stays disabled and the PIN screen is never shown.
- **Quiet hours:** an optional daily window (for example overnight) with no refreshes, picture changes or
  notification wakes. The screen catches up when it ends.
- **Notifications on standby**, like the stock app: grouped per message, per sender or per app; only new
  ones since it went to sleep, or all of them; wakes the screen to show a new one. Calls, music, progress
  and silent notifications are left out. The notification panel can be moved and resized like a widget.
  Pick its font (the phone's font, Roboto, serif, monospace or your own .ttf/.otf file); emoji always show
  in colour, even with a custom system font.
- Works with a PIN, pattern or password lock.

## Requirements

- A Bigme device that uses Bigme's standby app (`com.xrz.standby`). Developed and tested on a
  **HiBreak Pro, Android 14**. Other Bigme models with the same standby app should work but are untested.
- A Windows PC with [ADB (platform-tools)](https://developer.android.com/tools/releases/platform-tools),
  for a one-time setup. Mac/Linux users can run the same `adb` commands by hand (see below).

## Install

1. On the Bigme device, turn on **Developer options → USB debugging**, connect it to your PC and allow
   debugging when asked. `adb devices` should list it as `device`.
2. From the [latest release](https://github.com/joemk88/EinkStandby/releases/latest), download the zip
   for your computer (`…-Windows.zip`, or `…-Linux-Mac.zip`) and extract it. It holds the app and the
   install, update, backup and restore scripts.
3. Run the installer from the extracted folder:
   - **Windows:** double-click **`install-eink-standby.bat`**.
   - **Linux / macOS:** in that folder, run `bash install-eink-standby.sh` (needs `adb`, e.g.
     `sudo apt install adb` or `brew install android-platform-tools`).

   It:
   1. backs up Bigme's standby app to `standby.apk` in your home folder (so you can go back later),
   2. removes Bigme's standby app. It may print `Failure [DELETE_FAILED_INTERNAL_ERROR]`; that's normal,
      it is still removed,
   3. installs Eink Standby,
   4. grants its permissions (see [Permissions](#permissions)).
4. Open **Eink Standby** on the device, tap **EDIT LAYOUT** and add your widgets. Press power to try it.

### Without the scripts (any OS)

```sh
# back up the stock standby app
adb shell pm path com.xrz.standby          # prints package:/data/app/.../base.apk
adb pull /data/app/.../base.apk standby.apk  # the path it printed, without "package:"

# replace it
adb uninstall com.xrz.standby
adb install EinkStandby-v1.0.apk

# permissions
adb shell appops set io.github.joemk88.einkstandby SYSTEM_ALERT_WINDOW allow
adb shell pm grant io.github.joemk88.einkstandby android.permission.WRITE_SECURE_SETTINGS
adb shell appwidget grantbind --package io.github.joemk88.einkstandby
adb shell cmd notification allow_listener io.github.joemk88.einkstandby/io.github.joemk88.einkstandby.NotifyService

# Android Auto: stops Bigme's text-enhance halo on the car screen while standby is showing
adb shell service call xrz_display_policy_service 34 s16 io.github.joemk88.einkstandby i32 0
```

## Updating

Download the zip for your computer from the new release, extract it and run **`update-eink-standby.bat`** (Windows) or
`bash update-eink-standby.sh` (Linux / macOS). Your widgets, layout and
settings are kept.

## Going back to Bigme's standby

Run **`restore-stock-standby.bat`** (Windows) or `bash restore-stock-standby.sh` (Linux / macOS). It removes Eink Standby and reinstalls the backup from step 3.

If you used an early test version that was set up as a device admin, Android won't uninstall it until
that is removed: open Eink Standby, expand **Permissions**, tap **Remove device admin**, then run the
script again.

## Permissions

| Permission | Why |
|---|---|
| Display over other apps | Lets the standby screen start when the device goes to sleep. |
| Screen-off helper (accessibility service "Eink Standby screen off") | Switches the screen off again after each refresh, exactly like the power button, so fingerprint unlock keeps working. It reads nothing on screen. The app turns it on by itself when given `WRITE_SECURE_SETTINGS` over ADB (the install script does this); otherwise turn it on in Settings → Accessibility. |
| Widget access | Lets it show other apps' widgets, the same as a launcher. |
| Notification access | Shows notifications on the standby screen. Only needed if notifications are on. |
| See all apps | Needed to list every app's widgets, the same as launchers like Nova. |

Everything runs on the device. The app has no internet permission and collects nothing.

## Tips

- **A widget is empty?** Tap ⚙ next to it (in settings or the layout editor) to finish that widget's own
  setup, or ⟳ to ask its app to redraw it.
- **Widgets update when their own app runs.** Clocks are always current; for weather and similar, keep
  **Ask widgets to update on every refresh** on. Turn it off if it costs noticeable battery.
- **Too many notification cards?** Cards shrink to fit the notification panel. Make the panel taller in the
  layout editor for more detail.
- **Transparent mode doesn't refresh**, because a refresh would show the lock screen behind the widgets
  instead of the last screen (Bigme's own transparent mode has the same limit).
- **After a Bigme system update**, if Bigme's standby comes back, run `install-eink-standby.bat` again.

## How it works

When the screen turns off, Bigme's system calls the content provider `com.xrz.LogoProvider`
(`show_logo`), waits 1.5 s for the e-ink panel to update, then sleeps. On wake it calls `hide_logo`.
Eink Standby provides that same provider, so the system shows its screen instead of Bigme's.

For refreshes while asleep it uses a wake lock tagged `com.xrz.screensaver`, which Bigme's power manager
treats as "wake-up only" (panel refresh, no front light, no unlock), then switches the screen off again
with an accessibility "lock screen" action, the same as pressing the power button. (Device admin
`lockNow()` would also work, but Android then demands the PIN instead of the fingerprint on the next unlock.)

## Building from source

Open the folder in Android Studio and use **Build → Generate App Bundles or APKs → Generate APKs**.
Plain Java, no dependencies; min SDK 30, target SDK 34.

## Disclaimer

Not affiliated with or endorsed by Bigme. It replaces a system component on your device, so use it at
your own risk. Keep the backup of Bigme's standby app so you can always go back.

## Credits

App icon: **Owl** from [Lucide Lab](https://github.com/lucide-icons/lucide-lab) by Lucide Contributors,
used under the [ISC License](LICENSES/lucide-lab-ISC.txt).

In-app icons (settings, refresh, close, arrows...): [Material Icons](https://github.com/google/material-design-icons)
by Google, used under the [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0).

## License

The app's code is [MIT](LICENSE). The app icon is ISC and the in-app icons are Apache 2.0 (see [Credits](#credits)).
