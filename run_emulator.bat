@echo off
setlocal
set "ANDROID_HOME=F:\claude_env\android-sdk"
set "ANDROID_SDK_ROOT=F:\claude_env\android-sdk"
set "ANDROID_AVD_HOME=F:\claude_env\avd"
set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
set "EMU=%ANDROID_HOME%\emulator\emulator.exe"
set "AVD=xianji35"
set "AVD_DIR=%ANDROID_AVD_HOME%\%AVD%.avd"
set "APK=%~dp0dist\tongyan-1.0.0.apk"

echo [1/4] Checking for stale AVD lock files...
tasklist /FI "IMAGENAME eq qemu-system-x86_64.exe" 2>nul | find /I "qemu-system-x86_64.exe" >nul
if errorlevel 1 (
    for /d %%d in ("%AVD_DIR%\*.lock") do rd /S /Q "%%d" >nul 2>&1
    del /F /Q "%AVD_DIR%\*.lock" >nul 2>&1
    echo       Cleaned stale lock files.
) else (
    echo       Emulator is already running.
    goto :install
)

echo [2/4] Starting Android 15 Emulator (%AVD%)...
start "Android Emulator Log" cmd /k ""%EMU%" -avd %AVD% -gpu swiftshader_indirect -no-audio -no-snapshot-save"

:install
echo [3/4] Waiting for emulator to boot...
"%ADB%" start-server >nul 2>&1
"%ADB%" wait-for-device

:waitboot
set "BOOT="
for /f "usebackq delims=" %%i in (`"%ADB%" shell getprop sys.boot_completed 2^>nul`) do set "BOOT=%%i"
if not "%BOOT%"=="1" (
    timeout /t 2 /nobreak >nul
    goto :waitboot
)

timeout /t 2 /nobreak >nul
"%ADB%" shell wm dismiss-keyguard >nul 2>&1

echo [4/4] Installing and launching Tongyan App...
"%ADB%" install -r "%APK%"
"%ADB%" shell am start -W -n com.tongyan.app/.MainActivity

echo.
echo Done! Tongyan is now running in the Android emulator.
pause
