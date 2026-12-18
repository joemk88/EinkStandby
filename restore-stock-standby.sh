#!/usr/bin/env bash
# Removes Eink Standby and puts Bigme's stock standby app back.
PKG=io.github.joemk88.einkstandby
DIR="$(cd "$(dirname "$0")" && pwd)"
# Android won't uninstall an active device admin. If this fails, open Eink Standby,
# open Permissions and tap "Remove device admin", then run this script again.
adb shell dpm remove-active-admin $PKG/.AdminReceiver
adb uninstall $PKG
if adb shell pm list packages com.xrz.standby | grep -q "com.xrz.standby"; then
  adb shell pm enable com.xrz.standby
  exit 0
fi
STOCK="$HOME/standby.apk"
[ -f "$STOCK" ] || STOCK="$DIR/standby.apk"
if [ -f "$STOCK" ]; then
  adb install "$STOCK"
else
  echo "Stock standby APK not found. Expected $HOME/standby.apk"
fi
