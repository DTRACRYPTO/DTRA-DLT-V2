@echo off
setlocal

echo ==================================================
echo  DTRA Quantum - Windows Build Script
echo ==================================================

if not exist "gradlew.bat" (
    echo ERROR: gradlew.bat not found in repository root.
    exit /b 1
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

if not exist ".env" (
    if exist ".env.example" (
        copy /Y ".env.example" ".env" >NUL
    )
)

echo Running unit tests and building Android APK on Windows...
call gradlew.bat :app:testDebugUnitTest :app:assembleDebug --no-daemon
if errorlevel 1 (
    echo BUILD FAILED. Ensure JDK 17+ and Android SDK (ANDROID_HOME or ANDROID_SDK_ROOT) are configured.
    exit /b 1
)

if not exist ".build-outputs" mkdir ".build-outputs"
if exist "app\build\outputs\apk\debug\app-debug.apk" (
    copy /Y "app\build\outputs\apk\debug\app-debug.apk" ".build-outputs\app-debug.apk" >NUL
    echo.
    echo BUILD SUCCEEDED!
    echo Output APK: .build-outputs\app-debug.apk
)

endlocal
