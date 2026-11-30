@echo off
setlocal
set "SDK=%LOCALAPPDATA%\Android\Sdk"
set "ADB=%SDK%\platform-tools\adb.exe"
set "EMULATOR=%SDK%\emulator\emulator.exe"
set "SIM_APK=%~dp0simulator\build\outputs\apk\debug\simulator-debug.apk"

echo [1/5] Building :app and :simulator...
call "%~dp0gradlew.bat" :app:assembleDebug :simulator:assembleDebug
if errorlevel 1 (
    echo Failed to build APKs.
    exit /b 1
)

set "APP_APK="
for %%f in ("%~dp0app\build\outputs\apk\debug\*.apk") do set "APP_APK=%%~ff"

echo [2/5] Checking for Android emulator...
"%ADB%" start-server >nul 2>&1
"%ADB%" -e get-state >nul 2>&1
if errorlevel 1 (
    echo Starting emulator Medium_Phone_API_35...
    start "" "%EMULATOR%" -avd Medium_Phone_API_35
)

echo [3/5] Waiting for emulator boot...
"%ADB%" -e wait-for-device
:wait_boot
for /f "delims=" %%i in ('"%ADB%" -e shell getprop sys.boot_completed 2^>nul') do set "BOOT=%%i"
if not "%BOOT%"=="1" (
    timeout /t 2 /nobreak >nul
    goto wait_boot
)

echo [4/5] Installing KarooCockpit App and Simulator onto emulator...
if defined APP_APK (
    "%ADB%" -e install -r "%APP_APK%"
)
"%ADB%" -e install -r "%SIM_APK%"

echo [5/5] Launching KarooCockpit Simulator...
"%ADB%" -e shell am force-stop com.karoocockpit >nul 2>&1
"%ADB%" -e shell am force-stop com.karoocockpit.simulator >nul 2>&1
"%ADB%" -e shell am start -n com.karoocockpit.simulator/.CockpitSimulatorActivity
echo Done!
