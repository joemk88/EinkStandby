#!/usr/bin/env bash
# Installs a newer Eink Standby over the existing one (keeps settings, widgets and layout).
# Usage: put EinkStandby-*.apk next to this script, then run:  bash update-eink-standby.sh
#        or give the APK's path:                              bash update-eink-standby.sh path/to/EinkStandby.apk
PKG=io.github.joemk88.einkstandby
DIR="$(cd "$(dirname "$0")" && pwd)"
APK="$1"
[ -z "$APK" ] && APK="$(ls -1 "$DIR"/EinkStandby*.apk 2>/dev/null | sort -V | tail -n1)"
[ -z "$APK" ] && [ -f "$DIR/app/build/outputs/apk/debug/app-debug.apk" ] && APK="$DIR/app/build/outputs/apk/debug/app-debug.apk"
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "Could not find the Eink Standby APK. Put it next to this script or give its path."
  exit 1
fi
echo "Using $APK"
adb install -r "$APK" || exit 1
# Permissions added in later versions (harmless if already granted)
adb shell cmd notification allow_listener $PKG/$PKG.NotifyService
adb shell pm grant $PKG android.permission.WRITE_SECURE_SETTINGS
# Android Auto fix (github.com/joemk88/hibreak-android-auto-fix): Bigme's text-enhance
# shader follows whichever app is in front. While the phone sleeps during Android Auto that
# is Eink Standby, so the car screen would get halos. 0 = no text enhance for this app.
echo "Android Auto fix (a result containing 00000001 means it worked):"
adb shell service call xrz_display_policy_service 34 s16 $PKG i32 0
