@echo off
setlocal
rem Removes Eink Standby and puts Bigme's stock standby app back.
set PKG=io.github.joemk88.einkstandby
rem Android won't uninstall an active device admin. If this fails, open Eink Standby,
rem open Permissions and tap "Remove device admin", then run this script again.
adb shell dpm remove-active-admin %PKG%/.AdminReceiver
adb uninstall %PKG%
adb shell pm list packages com.xrz.standby | findstr /c:"com.xrz.standby" >nul && (
  adb shell pm enable com.xrz.standby
  goto :done
)
set "STOCK=%USERPROFILE%\standby.apk"
if not exist "%STOCK%" set "STOCK=%~dp0standby.apk"
if exist "%STOCK%" (
  adb install "%STOCK%"
) else (
  echo Stock standby APK not found. Expected %USERPROFILE%\standby.apk
)
:done
pause
