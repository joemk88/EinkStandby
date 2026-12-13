@echo off
setlocal
rem Eink Standby installer.
rem Replaces Bigme's stock standby app (com.xrz.standby) and grants the permissions it needs.
rem Usage: put EinkStandby-*.apk next to this script and double-click it,
rem        or drag the APK onto this script.
set PKG=io.github.joemk88.einkstandby

set "APK=%~1"
if "%APK%"=="" for %%F in ("%~dp0EinkStandby*.apk") do set "APK=%%~fF"
if "%APK%"=="" if exist "%~dp0app\build\outputs\apk\debug\app-debug.apk" set "APK=%~dp0app\build\outputs\apk\debug\app-debug.apk"
if "%APK%"=="" (
  echo Could not find the Eink Standby APK.
  echo Put EinkStandby-*.apk next to this script, or drag the APK onto it.
  pause
  exit /b 1
)
echo Using %APK%
echo.

rem 1. Back up the stock standby app (needed to undo with restore-stock-standby.bat)
call "%~dp0backup-stock-standby.bat" nopause

echo.
echo This removes Bigme's standby app (com.xrz.standby). Its own settings will be lost.
echo "Failure [DELETE_FAILED_INTERNAL_ERROR]" is normal - it still gets removed.
pause
adb uninstall com.xrz.standby

rem 2. Install Eink Standby
adb install -r "%APK%"
if errorlevel 1 (
  echo Install failed. If it says CONFLICTING_PROVIDER, the stock standby app is still installed.
  pause
  exit /b 1
)

rem 3. Permissions (all can also be granted from the app's Permissions section)
echo Granting permissions...
adb shell appops set %PKG% SYSTEM_ALERT_WINDOW allow
rem Lets the app switch on its own screen-off helper (accessibility), which turns the screen
rem off like the power button after a refresh, so fingerprint unlock keeps working.
adb shell pm grant %PKG% android.permission.WRITE_SECURE_SETTINGS
adb shell appwidget grantbind --package %PKG%
adb shell cmd notification allow_listener %PKG%/%PKG%.NotifyService
rem Android Auto fix (github.com/joemk88/hibreak-android-auto-fix): Bigme's text-enhance
rem shader follows whichever app is in front. While the phone sleeps during Android Auto that
rem is Eink Standby, so the car screen would get halos. 0 = no text enhance for this app.
echo Android Auto fix (a result containing 00000001 means it worked):
adb shell service call xrz_display_policy_service 34 s16 %PKG% i32 0

echo.
echo Done. Open "Eink Standby" on the device, tap EDIT LAYOUT to add widgets,
echo then press power to see your new standby screen.
pause
