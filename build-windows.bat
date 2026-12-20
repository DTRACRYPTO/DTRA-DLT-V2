@echo off
setlocal

set "MODE=%~1"
if "%MODE%"=="" set "MODE=debug"

echo ==================================================
echo  DTRA Quantum - Windows Build Script (%MODE%)
echo ==================================================

if not exist "gradlew.bat" (
    echo ERROR: gradlew.bat not found in repository root.
    exit /b 1
)

if not exist ".env" (
    if exist ".env.example" (
        copy /Y ".env.example" ".env" >NUL
    )
)

if not exist ".build-outputs" mkdir ".build-outputs"

if /I "%MODE%"=="release" (
    if "%KEYSTORE_PATH%"=="" set "KEYSTORE_PATH=%CD%\my-upload-key.jks"
    if not exist "%KEYSTORE_PATH%" (
        echo ERROR: Signing keystore not found at %KEYSTORE_PATH%.
        exit /b 1
    )
    if "%STORE_PASSWORD%"=="" (
        echo ERROR: STORE_PASSWORD environment variable is required.
        exit /b 1
    )
    if "%KEY_PASSWORD%"=="" (
        echo ERROR: KEY_PASSWORD environment variable is required.
        exit /b 1
    )
    echo Running tests, lint, and signed Android release APK + AAB build...
    call gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:bundleRelease --no-daemon
    if errorlevel 1 (
        echo RELEASE BUILD FAILED. Ensure JDK 21, Android SDK, and alias 'upload' keystore secrets are configured.
        exit /b 1
    )
    copy /Y "app\build\outputs\apk\release\app-release.apk" ".build-outputs\app-release.apk" >NUL
    copy /Y "app\build\outputs\bundle\release\app-release.aab" ".build-outputs\app-release.aab" >NUL
    powershell -NoProfile -Command "Get-FileHash '.build-outputs\app-release.apk','.build-outputs\app-release.aab' -Algorithm SHA256 | ForEach-Object { '{0}  {1}' -f $_.Hash.ToLower(), (Split-Path $_.Path -Leaf) } | Set-Content '.build-outputs\SHA256SUMS.txt'"
    echo.
    echo RELEASE BUILD SUCCEEDED!
    echo Outputs: .build-outputs\app-release.apk, .build-outputs\app-release.aab, .build-outputs\SHA256SUMS.txt
    exit /b 0
)

if not exist "debug.keystore" (
    if exist "debug.keystore.base64" (
        echo Restoring debug.keystore from debug.keystore.base64...
        powershell -NoProfile -Command "$b64 = (Get-Content 'debug.keystore.base64' -Raw) -replace '\s',''; [IO.File]::WriteAllBytes('debug.keystore', [Convert]::FromBase64String($b64))"
        if errorlevel 1 (
            echo ERROR: Failed to decode debug.keystore.base64.
            exit /b 1
        )
    )
)

echo Running unit tests and building Android debug APK on Windows...
call gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon
if errorlevel 1 (
    echo BUILD FAILED. Ensure JDK 21 and Android SDK (ANDROID_HOME or ANDROID_SDK_ROOT) are configured.
    exit /b 1
)

if exist "app\build\outputs\apk\debug\app-debug.apk" (
    copy /Y "app\build\outputs\apk\debug\app-debug.apk" ".build-outputs\app-debug.apk" >NUL
    echo.
    echo BUILD SUCCEEDED!
    echo Output APK: .build-outputs\app-debug.apk
)

endlocal
