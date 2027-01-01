@echo off
chcp 65001 >nul
setlocal EnableExtensions

echo ========================================================
echo   Note8 BT 리모컨 - Android APK 로컬 원클릭 빌드
echo ========================================================
echo.

where java >nul 2>&1 || (echo [오류] JDK 17이 필요합니다. & pause & exit /b 1)
where gradle >nul 2>&1 || (echo [오류] Gradle 8.x가 PATH에 없습니다. Android Studio 또는 GitHub Actions를 이용하세요. & pause & exit /b 1)

if not defined ANDROID_HOME (
    if defined ANDROID_SDK_ROOT (
        set "ANDROID_HOME=%ANDROID_SDK_ROOT%"
    ) else if exist "%LOCALAPPDATA%\Android\Sdk" (
        set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
    )
)

if not defined ANDROID_HOME (
    echo [오류] ANDROID_HOME(Android SDK 경로)을 찾지 못했습니다.
    echo Android Studio를 설치하거나 GitHub Actions(.github/workflows/build-apk.yml)로 자동 빌드하세요.
    pause
    exit /b 1
)

call gradle assembleDebug --no-daemon
if errorlevel 1 (
    echo [오류] APK 빌드에 실패했습니다.
    pause
    exit /b 1
)

echo.
echo [완료] APK 생성됨: app\build\outputs\apk\debug\app-debug.apk
where adb >nul 2>&1
if %ERRORLEVEL%==0 (
    echo 연결된 기기가 있다면 아래 명령으로 바로 설치할 수 있습니다:
    echo   adb install -r app\build\outputs\apk\debug\app-debug.apk
)
pause
