package com.note8.btremote.rfcomm

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.Executors

/**
 * 표준 Bluetooth SPP(RFCOMM) 클라이언트.
 * PC의 pc_bluetooth_server.py 와 줄바꿈 구분 JSON 프로토콜로 통신한다.
 */
@SuppressLint("MissingPermission")
class RfcommClient(
    private val onStatus: (String) -> Unit,
    private val onResponse: (String) -> Unit
) {
    companion object {
        // 표준 Serial Port Profile (SPP) UUID
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var socket: BluetoothSocket? = null
    @Volatile private var writer: BufferedWriter? = null
    @Volatile private var reader: BufferedReader? = null

    fun isConnected(): Boolean = socket?.isConnected == true

    fun connect(device: BluetoothDevice) {
        executor.execute {
            closeInternal()
            postStatus("SPP 연결 중: ${device.name ?: device.address}")
            try {
                val sock = device.createRfcommSocketToServiceRecord(SPP_UUID)
                sock.connect()
                socket = sock
                writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                postStatus("SPP 커맨드 서버 연결됨: ${device.name ?: device.address}")
            } catch (e: Exception) {
                closeInternal()
                postStatus("SPP 연결 실패: ${e.message ?: "PC 서버 실행 여부 확인"}")
            }
        }
    }

    fun sendCommand(cmd: String, token: String = "", arg: String = "") {
        executor.execute {
            val w = writer
            val r = reader
            if (w == null || r == null || socket?.isConnected != true) {
                postResponse("먼저 '커맨드 연결' 버튼으로 PC 서버에 연결하세요.")
                return@execute
            }
            try {
                val payload = JSONObject().apply {
                    put("cmd", cmd)
                    put("arg", arg)
                    if (token.isNotBlank()) put("token", token)
                }
                w.write(payload.toString())
                w.newLine()
                w.flush()

                val line = r.readLine()
                if (line != null) {
                    val res = JSONObject(line)
                    val ok = res.optBoolean("ok", false)
                    val msg = res.optString("message", line)
                    postResponse((if (ok) "성공: " else "거부/오류: ") + msg)
                } else {
                    postResponse("서버 연결이 종료되었습니다.")
                    closeInternal()
                }
            } catch (e: Exception) {
                postResponse("전송 오류: ${e.message}")
                closeInternal()
            }
        }
    }

    fun disconnect() {
        executor.execute {
            closeInternal()
            postStatus("SPP 연결 해제됨")
        }
    }

    fun release() {
        closeInternal()
        executor.shutdownNow()
    }

    private fun closeInternal() {
        try { reader?.close() } catch (_: Exception) {}
        try { writer?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        reader = null
        writer = null
        socket = null
    }

    private fun postStatus(msg: String) {
        mainHandler.post { onStatus(msg) }
    }

    private fun postResponse(msg: String) {
        mainHandler.post { onResponse(msg) }
    }
}
