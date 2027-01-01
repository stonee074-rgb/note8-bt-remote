#!/usr/bin/env python3
"""
Note8 BT 리모컨 — PC 블루투스 RFCOMM(SPP) 수신 서버
지원 환경:
  - Windows 10/11 (Python 3.9+ 내장 socket.AF_BLUETOOTH / BTPROTO_RFCOMM 사용)
  - Linux (Python socket.AF_BLUETOOTH + BlueZ)
  - macOS (표준 Python에 AF_BLUETOOTH가 없으므로 --serial /dev/cu.<포트> + pyserial 사용 권장)

보안 주의사항:
  - 임의 셸 명령어 실행(eval / shell=True)을 절대 허용하지 않습니다.
  - 모든 동작은 ALLOWED_COMMANDS 및 CUSTOM_WHITELIST에 등록된 키만 실행합니다.
  - 실제 사용 시 --token 또는 환경변수 BT_REMOTE_TOKEN으로 공유 비밀 토큰을 설정하세요.
"""

from __future__ import annotations

import argparse
import datetime
import hmac
import json
import os
import platform
import shutil
import socket
import subprocess
import sys
import webbrowser
from pathlib import Path
from typing import Callable, Dict, Tuple

OS_NAME = platform.system().lower()
DEFAULT_CHANNEL = 4


def _run(args: list[str]) -> Tuple[bool, str]:
    try:
        subprocess.Popen(args, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        return True, f"실행됨: {' '.join(args[:2])}"
    except Exception as exc:
        return False, f"실행 실패: {exc}"


def cmd_lock() -> Tuple[bool, str]:
    if OS_NAME == "windows":
        return _run(["rundll32.exe", "user32.dll,LockWorkStation"])
    if OS_NAME == "darwin":
        return _run(["pmset", "displaysleepnow"])
    return _run(["loginctl", "lock-session"])


def cmd_sleep() -> Tuple[bool, str]:
    if OS_NAME == "windows":
        return _run(["rundll32.exe", "powrprof.dll,SetSuspendState", "0,1,0"])
    if OS_NAME == "darwin":
        return _run(["pmset", "sleepnow"])
    return _run(["systemctl", "suspend"])


def _win_send_key(vk_code: int) -> Tuple[bool, str]:
    ps = f"(New-Object -ComObject WScript.Shell).SendKeys([char]{vk_code})"
    return _run(["powershell", "-NoProfile", "-Command", ps])


def cmd_vol_up() -> Tuple[bool, str]:
    if OS_NAME == "windows":
        return _win_send_key(175)  # VK_VOLUME_UP
    if OS_NAME == "darwin":
        return _run(["osascript", "-e", "set volume output volume ((output volume of (get volume settings)) + 10)"])
    return _run(["pactl", "set-sink-volume", "@DEFAULT_SINK@", "+5%"])


def cmd_vol_down() -> Tuple[bool, str]:
    if OS_NAME == "windows":
        return _win_send_key(174)  # VK_VOLUME_DOWN
    if OS_NAME == "darwin":
        return _run(["osascript", "-e", "set volume output volume ((output volume of (get volume settings)) - 10)"])
    return _run(["pactl", "set-sink-volume", "@DEFAULT_SINK@", "-5%"])


def cmd_vol_mute() -> Tuple[bool, str]:
    if OS_NAME == "windows":
        return _win_send_key(173)  # VK_VOLUME_MUTE
    if OS_NAME == "darwin":
        return _run(["osascript", "-e", "set volume output muted (not (output muted of (get volume settings)))"])
    return _run(["pactl", "set-sink-mute", "@DEFAULT_SINK@", "toggle"])


def cmd_screenshot() -> Tuple[bool, str]:
    desktop = Path.home() / "Desktop"
    desktop.mkdir(parents=True, exist_ok=True)
    ts = datetime.datetime.now().strftime("%Y%m%d_%H%M%S")
    out_file = desktop / f"note8_shot_{ts}.png"

    if OS_NAME == "windows":
        ps = (
            "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; "
            "$b = [System.Windows.Forms.SystemInformation]::VirtualScreen; "
            "$bmp = New-Object System.Drawing.Bitmap $b.Width, $b.Height; "
            "$g = [System.Drawing.Graphics]::FromImage($bmp); "
            "$g.CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size); "
            f"$bmp.Save('{out_file}');"
        )
        ok, _ = _run(["powershell", "-NoProfile", "-Command", ps])
        return ok, f"스크린샷 저장 요청: {out_file.name}"
    if OS_NAME == "darwin":
        return _run(["screencapture", str(out_file)])
    if shutil.which("gnome-screenshot"):
        return _run(["gnome-screenshot", "-f", str(out_file)])
    return False, "지원되는 스크린샷 도구(gnome-screenshot 등)를 찾지 못했습니다."


def cmd_browser() -> Tuple[bool, str]:
    url = "https://www.google.com"
    webbrowser.open(url)
    return True, f"브라우저 열기 완료: {url}"


# 기본 허용 명령어 화이트리스트
ALLOWED_COMMANDS: Dict[str, Callable[[], Tuple[bool, str]]] = {
    "lock": cmd_lock,
    "sleep": cmd_sleep,
    "vol_up": cmd_vol_up,
    "vol_down": cmd_vol_down,
    "vol_mute": cmd_vol_mute,
    "screenshot": cmd_screenshot,
    "browser": cmd_browser,
}

# 사용자 지정 허용 목록 (--allow-custom 사용 시에만 활성화)
CUSTOM_WHITELIST: Dict[str, list[str]] = {
    "open_notepad": ["notepad.exe"] if OS_NAME == "windows" else (["open", "-a", "TextEdit"] if OS_NAME == "darwin" else ["gedit"]),
    "open_calc": ["calc.exe"] if OS_NAME == "windows" else (["open", "-a", "Calculator"] if OS_NAME == "darwin" else ["gnome-calculator"]),
}


def handle_payload(raw: str, token: str | None, allow_custom: bool) -> dict:
    try:
        data = json.loads(raw)
    except json.JSONDecodeError:
        return {"ok": False, "message": "잘못된 JSON 형식입니다."}

    if not isinstance(data, dict):
        return {"ok": False, "message": "JSON 객체만 허용됩니다."}

    if token:
        recv_token = str(data.get("token", ""))
        if not hmac.compare_digest(recv_token, token):
            return {"ok": False, "message": "인증 토큰이 일치하지 않습니다."}

    cmd = str(data.get("cmd", "")).strip()
    arg = str(data.get("arg", "")).strip()

    if cmd == "custom":
        if not allow_custom:
            return {"ok": False, "message": "사용자 지정 명령어가 비활성화되어 있습니다 (--allow-custom 필요)."}
        target = CUSTOM_WHITELIST.get(arg)
        if not target:
            return {"ok": False, "message": f"허용되지 않은 사용자 지정 키: {arg}"}
        ok, msg = _run(target)
        return {"ok": ok, "cmd": cmd, "arg": arg, "message": msg}

    handler = ALLOWED_COMMANDS.get(cmd)
    if not handler:
        return {"ok": False, "message": f"허용되지 않은 명령어: {cmd}"}

    ok, msg = handler()
    return {"ok": ok, "cmd": cmd, "message": msg}


def serve_rfcomm(adapter_addr: str, channel: int, token: str | None, allow_custom: bool) -> None:
    if not hasattr(socket, "AF_BLUETOOTH") or not hasattr(socket, "BTPROTO_RFCOMM"):
        print("[오류] 현재 Python/OS 환경은 socket.AF_BLUETOOTH(RFCOMM)를 직접 지원하지 않습니다.")
        print("  - Windows: Python 3.9+ 공식 배포판 사용")
        print("  - macOS: --serial /dev/cu.<Bluetooth포트> 모드(pyserial 필요) 사용 또는 Bluetooth HID 모드 이용")
        sys.exit(1)

    server_sock = socket.socket(socket.AF_BLUETOOTH, socket.SOCK_STREAM, socket.BTPROTO_RFCOMM)
    bind_addr = adapter_addr or getattr(socket, "BDADDR_ANY", "00:00:00:00:00:00")
    try:
        server_sock.bind((bind_addr, channel))
        server_sock.listen(1)
        print(f"[대기] RFCOMM 채널 {channel}에서 갤럭시 노트8 연결을 기다립니다... (바인드: {bind_addr})")
        while True:
            client_sock, client_info = server_sock.accept()
            print(f"[연결됨] {client_info}")
            buf = ""
            try:
                while True:
                    chunk = client_sock.recv(1024)
                    if not chunk:
                        break
                    buf += chunk.decode("utf-8", errors="replace")
                    while "\n" in buf:
                        line, buf = buf.split("\n", 1)
                        line = line.strip()
                        if not line:
                            continue
                        resp = handle_payload(line, token, allow_custom)
                        print(f"  <- {line}  =>  {resp['message']}")
                        client_sock.sendall((json.dumps(resp, ensure_ascii=False) + "\n").encode("utf-8"))
            except OSError as exc:
                print(f"[연결 오류] {exc}")
            finally:
                client_sock.close()
                print(f"[종료] {client_info}")
    finally:
        server_sock.close()


def serve_serial(port: str, baud: int, token: str | None, allow_custom: bool) -> None:
    try:
        import serial  # type: ignore
    except ImportError:
        print("[오류] 시리얼 모드는 pyserial이 필요합니다: pip install pyserial")
        sys.exit(1)

    print(f"[대기] 시리얼 포트 {port} ({baud} bps) 수신 중...")
    with serial.Serial(port, baud, timeout=1) as ser:
        while True:
            line = ser.readline().decode("utf-8", errors="replace").strip()
            if not line:
                continue
            resp = handle_payload(line, token, allow_custom)
            print(f"  <- {line}  =>  {resp['message']}")
            ser.write((json.dumps(resp, ensure_ascii=False) + "\n").encode("utf-8"))


def main() -> None:
    parser = argparse.ArgumentParser(description="Note8 BT 리모컨 PC 수신 서버 (화이트리스트 기반)")
    parser.add_argument("--addr", default="", help="PC 블루투스 어댑터 MAC 주소 (비우면 자동)")
    parser.add_argument("--channel", type=int, default=DEFAULT_CHANNEL, help="RFCOMM 채널 번호 (기본: 4)")
    parser.add_argument("--serial", default="", help="macOS/COM 시리얼 포트 경로 (예: /dev/cu.Bluetooth-Incoming-Port 또는 COM5)")
    parser.add_argument("--baud", type=int, default=9600, help="시리얼 통신 속도 (기본: 9600)")
    parser.add_argument("--token", default=os.environ.get("BT_REMOTE_TOKEN", ""), help="공유 비밀 인증 토큰 (환경변수 BT_REMOTE_TOKEN 지원)")
    parser.add_argument("--allow-custom", action="store_true", help="CUSTOM_WHITELIST 항목 실행 허용")
    args = parser.parse_args()

    token = args.token.strip() or None
    if not token:
        print("[보안 경고] 인증 토큰이 설정되지 않았습니다. 실사용 시 --token <비밀값> 또는 BT_REMOTE_TOKEN 설정을 권장합니다.")
    if args.allow_custom:
        print(f"[주의] 사용자 지정 화이트리스트 활성화됨: {', '.join(CUSTOM_WHITELIST.keys())}")

    if args.serial:
        serve_serial(args.serial, args.baud, token, args.allow_custom)
    else:
        serve_rfcomm(args.addr, args.channel, token, args.allow_custom)


if __name__ == "__main__":
    main()
