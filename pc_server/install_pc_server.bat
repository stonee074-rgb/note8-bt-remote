@echo off
chcp 65001 >nul
setlocal EnableExtensions

echo ========================================================
echo   Note8 BT 리모컨 - Windows PC 서버 원클릭 빌드/설치
echo ========================================================
echo.

set "SCRIPT_DIR=%~dp0"
set "INSTALL_DIR=%LOCALAPPDATA%\Note8BtRemote"
set "VENV_DIR=%SCRIPT_DIR%.build_venv"
set "PY_CMD="

where py >nul 2>&1
if %ERRORLEVEL%==0 (
    py -3 --version >nul 2>&1 && set "PY_CMD=py -3"
)
if not defined PY_CMD (
    where python >nul 2>&1
    if %ERRORLEVEL%==0 set "PY_CMD=python"
)

if not defined PY_CMD (
    echo [오류] Python 3.9 이상이 설치되어 있지 않습니다.
    echo https://www.python.org/downloads/ 에서 Python을 설치할 때
    echo 반드시 "Add Python to PATH" 옵션을 체크하세요.
    pause
    exit /b 1
)

echo [1/5] Python 버전 확인 중...
%PY_CMD% -c "import sys, socket; assert sys.version_info >= (3, 9), 'Python 3.9+ 필요'; assert hasattr(socket, 'AF_BLUETOOTH'), 'AF_BLUETOOTH 미지원'"
if errorlevel 1 (
    echo [오류] Python 3.9 이상 공식 Windows 배포판이 필요합니다.
    pause
    exit /b 1
)

echo [2/5] 빌드 전용 가상환경 준비 및 PyInstaller 설치 중...
if not exist "%VENV_DIR%" (
    %PY_CMD% -m venv "%VENV_DIR%"
)
"%VENV_DIR%\Scripts\python.exe" -m pip install --upgrade pip >nul
"%VENV_DIR%\Scripts\python.exe" -m pip install pyinstaller
if errorlevel 1 (
    echo [오류] PyInstaller 설치에 실패했습니다. 인터넷 연결을 확인하세요.
    pause
    exit /b 1
)

echo [3/5] Note8BtServer.exe 단일 실행 파일 빌드 중...
pushd "%SCRIPT_DIR%"
"%VENV_DIR%\Scripts\pyinstaller.exe" --onefile --console --clean --noconfirm --name Note8BtServer pc_bluetooth_server.py
set "BUILD_RC=%ERRORLEVEL%"
popd
if not "%BUILD_RC%"=="0" (
    echo [오류] EXE 빌드에 실패했습니다.
    pause
    exit /b 1
)

echo [4/5] 설치 폴더(%INSTALL_DIR%)로 복사 및 실행 스크립트 생성 중...
if not exist "%INSTALL_DIR%" mkdir "%INSTALL_DIR%"
copy /Y "%SCRIPT_DIR%dist\Note8BtServer.exe" "%INSTALL_DIR%\Note8BtServer.exe" >nul

(
    echo @echo off
    echo chcp 65001 ^>nul
    echo echo Note8 BT 리모컨 PC 서버 시작
    echo set /p BT_TOKEN="보안 토큰 입력 (엔터 시 토큰 없이 실행): "
    echo if "%%BT_TOKEN%%"=="" ^(
    echo     "%INSTALL_DIR%\Note8BtServer.exe"
    echo ^) else ^(
    echo     "%INSTALL_DIR%\Note8BtServer.exe" --token "%%BT_TOKEN%%"
    echo ^)
    echo pause
) > "%INSTALL_DIR%\start_server.bat"

echo [5/5] 바탕화면 바로가기 생성 중...
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ws = New-Object -ComObject WScript.Shell; " ^
  "$sc = $ws.CreateShortcut([Environment]::GetFolderPath('Desktop') + '\Note8 BT PC 서버.lnk'); " ^
  "$sc.TargetPath = '%INSTALL_DIR%\start_server.bat'; " ^
  "$sc.WorkingDirectory = '%INSTALL_DIR%'; " ^
  "$sc.Description = 'Galaxy Note 8 Bluetooth PC Command Server'; " ^
  "$sc.Save()"

echo.
echo [완료] 설치가 끝났습니다!
echo   - 실행 파일: %INSTALL_DIR%\Note8BtServer.exe
echo   - 바탕화면 바로가기: Note8 BT PC 서버
echo.
pause
