## What's new in v1.2.1

* Control centre fix: if Bigme's control centre was open when the phone went to sleep, it stayed on screen instead of the standby screen. It now closes first.
* No more white strip at the top: the status bar area could sometimes show as a white strip over the standby screen.
* Version shown in the app: under the title, and at the bottom of the settings with a link to check for updates.
* Linux and Mac support: install, update and restore scripts for Linux and Mac, alongside the Windows ones.
* One download: everything you need now comes in a single zip for your computer.

## Which file do I need?

* Windows: `EinkStandby-v1.2.1-Windows.zip`
* Linux / Mac: `EinkStandby-v1.2.1-Linux-Mac.zip`
* `EinkStandby-v1.2.1.apk` on its own is only needed if you install with your own ADB commands.

(Ignore the "Source code" files. GitHub adds those automatically.)

## First-time install

1. Install [ADB (platform-tools)](https://developer.android.com/tools/releases/platform-tools) on your computer and turn on USB debugging on the device. On Linux you can use `sudo apt install adb`, on Mac `brew install android-platform-tools`.
2. Download the zip for your computer and extract it. On Windows, if adb isn't on your PATH, put the extracted files in the platform-tools folder.
3. Run the installer from the extracted folder:
   * Windows: double-click `install-eink-standby.bat`
   * Linux / Mac: run `bash install-eink-standby.sh`

   It backs up Bigme's standby screensaver app first and uninstalls it. Run `restore-stock-standby.bat` (Windows) or `bash restore-stock-standby.sh` (Linux / Mac) to revert back to the original Bigme standby screensaver app.

## Updating from a previous version

1. Download the zip for your computer and extract it.
2. Connect the device with USB debugging on and run the update script:
   * Windows: double-click `update-eink-standby.bat`
   * Linux / Mac: run `bash update-eink-standby.sh`

Your settings, widgets and layout are kept, so there's no need to run the installer again.

Full instructions are in the [README](https://github.com/joemk88/EinkStandby#install). Tested on HiBreak Pro B/W (Android 14). Not yet supported on the HiBreak Dual or B7 Pro.
