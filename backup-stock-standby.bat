@echo off
setlocal
rem Saves Bigme's stock standby app (com.xrz.standby) to %USERPROFILE%\standby.apk,
rem so restore-stock-standby.bat can put it back later.
if exist "%USERPROFILE%\standby.apk" (
  echo Backup already exists: %USERPROFILE%\standby.apk
  goto :done
)
adb shell pm path com.xrz.standby | findstr /c:"package:" >nul || (
  echo com.xrz.standby is not installed - nothing to back up.
  goto :done
)
rem Copy on the device first (avoids line-ending problems with the path), then pull.
adb shell "cp \"$(pm path com.xrz.standby | head -n1 | cut -d: -f2)\" /sdcard/standby_backup.apk"
adb pull /sdcard/standby_backup.apk "%USERPROFILE%\standby.apk"
adb shell rm /sdcard/standby_backup.apk
if exist "%USERPROFILE%\standby.apk" echo Saved stock standby app to %USERPROFILE%\standby.apk
:done
if /i not "%~1"=="nopause" pause
