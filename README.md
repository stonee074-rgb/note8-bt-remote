# Note8 BT 커맨드 리모컨 (Android APK + Windows EXE 자동 빌드 포함)

갤럭시 노트8(Android 9 / API 28)에서 PC(Windows 중심, macOS 호환 안내 포함)를 블루투스로 원격 제어하는 프로젝트입니다.

## 가장 빠른 빌드 방법 (PC에 Android Studio / Python 설치 불필요)
이 폴더 전체를 GitHub 새 저장소에 업로드하면 Actions가 자동으로 두 파일을 생성합니다.
1. **Android APK**: GitHub 상단 `Actions` → `Build Android APK` → 완료 후 Artifacts에서 `note8-bt-remote-apk` 다운로드 → 압축 해제 후 `app-debug.apk`를 갤럭시 노트8에 설치.
2. **Windows 실행 파일(.exe)**: `Actions` → `Build Windows EXE` → Artifacts에서 `note8-bt-pc-server-exe` 다운로드 → `Note8BtServer.exe` 실행.

## 로컬 원클릭 빌드/설치 방법
- **Windows PC 서버(.exe 자동 생성 + 바탕화면 바로가기)**: `pc_server/install_pc_server.bat` 더블클릭 (Python 3.9+ 필요, 제거는 `pc_server/uninstall_pc_server.bat`).
- **Android APK 로컬 빌드**: JDK 17 + Android SDK + Gradle이 설치된 환경에서 `build_apk_windows.bat` 또는 `./build_apk_mac_linux.sh` 실행.

## 보안 주의사항
- `pc_bluetooth_server.py`는 임의 셸 명령 실행을 차단하고 `ALLOWED_COMMANDS` / `CUSTOM_WHITELIST`에 등록된 키만 실행합니다.
- 공용 환경에서는 반드시 `--token <비밀값>` 또는 환경변수 `BT_REMOTE_TOKEN`을 설정해 사용하세요.
