@echo off
chcp 65001 >nul
set "INSTALL_DIR=%LOCALAPPDATA%\Note8BtRemote"

if exist "%INSTALL_DIR%" (
    rmdir /S /Q "%INSTALL_DIR%"
    echo 설치 폴더를 삭제했습니다: %INSTALL_DIR%
) else (
    echo 설치 폴더가 없습니다.
)

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$p = [Environment]::GetFolderPath('Desktop') + '\Note8 BT PC 서버.lnk'; " ^
  "if (Test-Path $p) { Remove-Item $p -Force; Write-Host '바탕화면 바로가기를 삭제했습니다.' }"

pause
