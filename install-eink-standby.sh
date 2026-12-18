#!/usr/bin/env bash
# Eink Standby installer for Linux and macOS.
# Replaces Bigme's stock standby app (com.xrz.standby) and grants the permissions it needs.
# Usage: put EinkStandby-*.apk next to this script, then run:  bash install-eink-standby.sh
#        or give the APK's path:                              bash install-eink-standby.sh path/to/EinkStandby.apk
PKG=io.github.joemk88.einkstandby
DIR="$(cd "$(dirname "$0")" && pwd)"

if ! command -v adb >/dev/null; then
  echo "adb not found. Install Android platform-tools first (e.g. sudo apt install adb, or brew install android-platform-tools)."
  exit 1
fi

APK="$1"
[ -z "$APK" ] && APK="$(ls -1 "$DIR"/EinkStandby*.apk 2>/dev/null | sort -V | tail -n1)"
[ -z "$APK" ] && [ -f "$DIR/app/build/outputs/apk/debug/app-debug.apk" ] && APK="$DIR/app/build/outputs/apk/debug/app-debug.apk"
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "Could not find the Eink Standby APK."
  echo "Put EinkStandby-*.apk next to this script, or give its path: bash install-eink-standby.sh <apk>"
  exit 1
fi
echo "Using $APK"
echo

# 1. Back up the stock standby app (needed to undo with restore-stock-standby.sh)
bash "$DIR/backup-stock-standby.sh"

echo
echo "This removes Bigme's standby app (com.xrz.standby). Its own settings will be lost."
echo '"Failure [DELETE_FAILED_INTERNAL_ERROR]" is normal - it still gets removed.'
read -rp "Press Enter to continue, or Ctrl+C to stop... " _
adb uninstall com.xrz.standby

# 2. Install Eink Standby
if ! adb install -r "$APK"; then
  echo "Install failed. If it says CONFLICTING_PROVIDER, the stock standby app is still installed."
  exit 1
fi

# 3. Permissions (all can also be granted from the app's Permissions section)
echo "Granting permissions..."
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
# Lets the app switch on its own screen-off helper (accessibility), which turns the screen
# off like the power button after a refresh, so fingerprint unlock keeps working.
adb shell pm grant $PKG android.permission.WRITE_SECURE_SETTINGS
adb shell appwidget grantbind --package $PKG
adb shell cmd notification allow_listener $PKG/$PKG.NotifyService
# Android Auto fix (github.com/joemk88/hibreak-android-auto-fix): Bigme's text-enhance
# shader follows whichever app is in front. While the phone sleeps during Android Auto that
# is Eink Standby, so the car screen would get halos. 0 = no text enhance for this app.
echo "Android Auto fix (a result containing 00000001 means it worked):"
adb shell service call xrz_display_policy_service 34 s16 $PKG i32 0

echo
echo 'Done. Open "Eink Standby" on the device, tap EDIT LAYOUT to add widgets,'
echo "then press power to see your new standby screen."
