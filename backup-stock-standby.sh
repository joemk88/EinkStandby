#!/usr/bin/env bash
# Saves Bigme's stock standby app (com.xrz.standby) to ~/standby.apk,
# so restore-stock-standby.sh can put it back later.
OUT="$HOME/standby.apk"
if [ -f "$OUT" ]; then
  echo "Backup already exists: $OUT"
  exit 0
fi
if ! adb shell pm path com.xrz.standby | grep -q "package:"; then
  echo "com.xrz.standby is not installed - nothing to back up."
  exit 0
fi
# Copy on the device first, then pull. Single quotes: the $(...) part runs on the device.
adb shell 'cp "$(pm path com.xrz.standby | head -n1 | cut -d: -f2)" /sdcard/standby_backup.apk'
adb pull /sdcard/standby_backup.apk "$OUT"
adb shell rm /sdcard/standby_backup.apk
[ -f "$OUT" ] && echo "Saved stock standby app to $OUT"
