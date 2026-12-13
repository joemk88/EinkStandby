## What's new in v1.2

- **Emoji in notifications:** emoji now show in colour even with a custom system font (they used to appear as striped boxes).
- **Notification font:** choose the phone's font, Roboto, serif, monospace or your own `.ttf`/`.otf` file under *Notification settings → Font*.
- **Alarms:** an alarm going off while the standby screen is up can be snoozed or dismissed straight away, without unlocking first.
- **Widget settings button works for every widget:** widgets without a settings screen of their own (like KWGT) now open the same way as when you tap them.
- **Icons:** the app's buttons and arrows no longer turn into striped boxes with a custom system font.
- **Android Auto:** the install and update scripts now switch off Bigme's text-enhance effect for Eink Standby, so the car screen doesn't get halos while the phone sleeps (from [hibreak-android-auto-fix](https://github.com/joemk88/hibreak-android-auto-fix)).
- "Show last refresh time" is now off by default.

## First-time install

1. Install [ADB (platform-tools)](https://developer.android.com/tools/releases/platform-tools) on a Windows PC and turn on USB debugging on the device.
2. Download `EinkStandby-v1.2.apk` and the four `.bat` files below into one folder (or into the platform-tools folder if adb isn't on your PATH).
3. Run `install-eink-standby.bat`. It backs up Bigme's standby app first; `restore-stock-standby.bat` puts it back.

## Updating from a previous version

1. Download `EinkStandby-v1.2.apk` and `update-eink-standby.bat` into the same folder as before, and delete the old APK (or drag the new APK onto the script).
2. Connect the device with USB debugging on and run `update-eink-standby.bat`.

Your settings, widgets and layout are kept, so there's no need to run the installer again.

Full instructions are in the [README](https://github.com/joemk88/EinkStandby#install). Tested on HiBreak Pro (Android 14).
