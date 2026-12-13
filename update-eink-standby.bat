@echo off
setlocal
rem Installs a newer Eink Standby over the existing one (keeps settings, widgets and layout).
rem Usage: put EinkStandby-*.apk next to this script and double-click it, or drag the APK onto it.
set PKG=io.github.joemk88.einkstandby
set "APK=%~1"
if "%APK%"=="" for %%F in ("%~dp0EinkStandby*.apk") do set "APK=%%~fF"
if "%APK%"=="" if exist "%~dp0app\build\outputs\apk\debug\app-debug.apk" set "APK=%~dp0app\build\outputs\apk\debug\app-debug.apk"
if "%APK%"=="" (
  echo Could not find the Eink Standby APK. Put it next to this script or drag it onto it.
  pause
  exit /b 1
)
echo Using %APK%
adb install -r "%APK%"
rem Permissions added in later versions (harmless if already granted)
adb shell cmd notification allow_listener %PKG%/%PKG%.NotifyService
adb shell pm grant %PKG% android.permission.WRITE_SECURE_SETTINGS
rem Android Auto fix (github.com/joemk88/hibreak-android-auto-fix): Bigme's text-enhance
rem shader follows whichever app is in front. While the phone sleeps during Android Auto that
rem is Eink Standby, so the car screen would get halos. 0 = no text enhance for this app.
echo Android Auto fix (a result containing 00000001 means it worked):
adb shell service call xrz_display_policy_service 34 s16 %PKG% i32 0
pause
