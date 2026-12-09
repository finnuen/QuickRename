@echo off
rem Builds QuickRename. One command, from a clean clone, ending with the APK path.
rem
rem   build.bat                 bump the version, run the tests, build the APK
rem   build.bat --keep-version  build the version already in version.txt
rem   build.bat --version 1.4   build as 1.4 and remember that
rem
rem The version lives in version.txt and is written here, never by hand. It is bumped
rem before the build (so the APK, versionName and versionCode all agree) and put back
rem if the build fails.
rem
rem With keystore.properties this builds the release APK. A clean clone has no key, so it
rem builds a debug-signed APK whose name ends in -debug and says why: such an APK is for
rem testing only, because it could never be updated over by the release key.

setlocal enabledelayedexpansion
cd /d "%~dp0"

if not defined JAVA_HOME set "JAVA_HOME=%LOCALAPPDATA%\Programs\jdk21"
if not defined ANDROID_HOME (
  if exist "E:\Android\Sdk\platform-tools\adb.exe" (
    set "ANDROID_HOME=E:\Android\Sdk"
  ) else (
    set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
  )
)
if not defined ANDROID_SDK_ROOT set "ANDROID_SDK_ROOT=%ANDROID_HOME%"

if not exist "%JAVA_HOME%\bin\java.exe" (
  echo [build] Java not found at "%JAVA_HOME%". Set JAVA_HOME and run again.
  exit /b 1
)
if not exist "%ANDROID_HOME%\platform-tools\adb.exe" (
  echo [build] Android SDK not found at "%ANDROID_HOME%". Set ANDROID_HOME and run again.
  exit /b 1
)

set "TEST="
if not exist "keystore.properties" (
  set "TEST=1"
  echo [build] keystore.properties is missing: this machine has no release key.
  echo [build] Building a DEBUG-signed APK for testing; its name ends in -debug and it
  echo [build] must not be published, because the release key could never update it.
)

set "KEEP="
set "WANTED="

:parse
if "%~1"=="" goto parsed
if /i "%~1"=="--keep-version" set "KEEP=1"
if /i "%~1"=="--version" (
  set "WANTED=%~2"
  shift
)
shift
goto parse
:parsed

set /p CURRENT=<version.txt
set "CURRENT=%CURRENT: =%"
set "ORIGINAL=%CURRENT%"

if defined WANTED (
  set "NEW=%WANTED%"
) else if defined KEEP (
  set "NEW=%CURRENT%"
) else (
  for /f "tokens=1,2 delims=." %%a in ("%CURRENT%") do (
    set /a NEXT=%%b+1
    set "NEW=%%a.!NEXT!"
  )
)

echo [build] QuickRename %NEW% ^(was %CURRENT%^)
> version.txt echo %NEW%

if defined TEST (
  call gradlew.bat --no-daemon test assembleDebug
) else (
  call gradlew.bat --no-daemon test assembleRelease
)
if errorlevel 1 (
  > version.txt echo %ORIGINAL%
  echo [build] Build failed. version.txt is back at %ORIGINAL%.
  exit /b 1
)

if defined TEST (
  set "APK=app\build\outputs\apk\debug\app-debug.apk"
  set "NAME=QuickRename_v%NEW%-debug.apk"
) else (
  set "APK=app\build\outputs\apk\release\app-release.apk"
  set "NAME=QuickRename_v%NEW%.apk"
)
if not exist "%APK%" (
  > version.txt echo %ORIGINAL%
  echo [build] Gradle finished but produced no APK.
  exit /b 1
)

if not exist "build" mkdir "build"
copy /y "%APK%" "build\%NAME%" >nul
if errorlevel 1 (
  echo [build] Could not copy the APK into build\.
  exit /b 1
)

echo.
echo [build] %CD%\build\%NAME%
endlocal
