package com.note8.btremote.hid

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

/**
 * Android 9(API 28)+ BluetoothHidDevice 제어기.
 * 별도 PC 프로그램 없이 Windows/macOS와 블루투스 페어링만으로 키보드·마우스·미디어 제어 가능.
 */
@SuppressLint("MissingPermission")
class HidController(
    private val context: Context,
    private val adapter: BluetoothAdapter?,
    private val onStatus: (String) -> Unit
) {
    private var hidDevice: BluetoothHidDevice? = null
    private var connectedHost: BluetoothDevice? = null
    private var isAppRegistered = false
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = proxy as BluetoothHidDevice
                registerApp()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null
                connectedHost = null
                isAppRegistered = false
                postStatus("HID 서비스 연결 해제됨")
            }
        }
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            isAppRegistered = registered
            postStatus(
                if (registered) "HID 프로필 등록 완료 (연결 가능)"
                else "HID 프로필 등록 해제됨"
            )
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connectedHost = device
                    postStatus("HID 연결됨: ${device.name ?: device.address}")
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    postStatus("HID 연결 중: ${device.name ?: device.address}")
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (connectedHost?.address == device.address) {
                        connectedHost = null
                    }
                    postStatus("HID 연결 해제됨: ${device.name ?: device.address}")
                }
            }
        }
    }

    fun start(): Boolean {
        val bt = adapter ?: run {
            postStatus("이 기기는 블루투스를 지원하지 않습니다.")
            return false
        }
        val ok = bt.getProfileProxy(context, profileListener, BluetoothProfile.HID_DEVICE)
        if (!ok) {
            postStatus("HID Device 프로필을 가져올 수 없습니다 (기기 지원 여부 확인).")
        }
        return ok
    }

    private fun registerApp() {
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "Note8 BT Remote",
            "Wireless Keyboard/Mouse/Media",
            "Note8Custom",
            BluetoothHidDevice.SUBCLASS1_COMBO,
            HidDescriptor.DESCRIPTOR
        )
        val ok = hidDevice?.registerApp(sdp, null, null, executor, hidCallback) ?: false
        if (!ok) {
            postStatus("HID 앱 등록 실패 (다른 HID 앱 종료 후 재시도).")
        }
    }

    fun connect(device: BluetoothDevice): Boolean {
        val service = hidDevice ?: run {
            postStatus("HID 서비스가 아직 준비되지 않았습니다.")
            return false
        }
        if (!isAppRegistered) {
            registerApp()
        }
        return service.connect(device)
    }

    fun disconnect() {
        val host = connectedHost ?: return
        hidDevice?.disconnect(host)
    }

    fun release() {
        try {
            hidDevice?.unregisterApp()
            adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice)
        } catch (_: Exception) {
        }
        hidDevice = null
        connectedHost = null
        isAppRegistered = false
        executor.shutdownNow()
    }

    fun isConnected(): Boolean = connectedHost != null && hidDevice != null

    fun sendMouse(buttons: Int, dx: Int, dy: Int, wheel: Int = 0): Boolean {
        val host = connectedHost ?: return false
        val report = byteArrayOf(
            (buttons and 0x07).toByte(),
            dx.coerceIn(-127, 127).toByte(),
            dy.coerceIn(-127, 127).toByte(),
            wheel.coerceIn(-127, 127).toByte()
        )
        return hidDevice?.sendReport(host, HidDescriptor.REPORT_ID_MOUSE, report) ?: false
    }

    fun clickMouse(buttonMask: Int) {
        executor.execute {
            sendMouse(buttonMask, 0, 0, 0)
            Thread.sleep(35)
            sendMouse(0, 0, 0, 0)
        }
    }

    fun sendKey(modifier: Byte, keyCode: Byte) {
        val host = connectedHost ?: return
        val down = byteArrayOf(modifier, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00)
        val up = ByteArray(8)
        executor.execute {
            hidDevice?.sendReport(host, HidDescriptor.REPORT_ID_KEYBOARD, down)
            Thread.sleep(25)
            hidDevice?.sendReport(host, HidDescriptor.REPORT_ID_KEYBOARD, up)
        }
    }

    fun sendText(text: String) {
        val host = connectedHost ?: return
        executor.execute {
            val up = ByteArray(8)
            for (ch in text) {
                val stroke = HidKeyCodes.fromChar(ch) ?: continue
                val down = byteArrayOf(stroke.modifier, 0x00, stroke.keyCode, 0x00, 0x00, 0x00, 0x00, 0x00)
                hidDevice?.sendReport(host, HidDescriptor.REPORT_ID_KEYBOARD, down)
                Thread.sleep(22)
                hidDevice?.sendReport(host, HidDescriptor.REPORT_ID_KEYBOARD, up)
                Thread.sleep(18)
            }
        }
    }

    fun sendMediaKey(usageId: Int) {
        val host = connectedHost ?: return
        val low = (usageId and 0xFF).toByte()
        val high = ((usageId shr 8) and 0xFF).toByte()
        val down = byteArrayOf(low, high)
        val up = byteArrayOf(0x00, 0x00)
        executor.execute {
            hidDevice?.sendReport(host, HidDescriptor.REPORT_ID_CONSUMER, down)
            Thread.sleep(40)
            hidDevice?.sendReport(host, HidDescriptor.REPORT_ID_CONSUMER, up)
        }
    }

    private fun postStatus(msg: String) {
        mainHandler.post { onStatus(msg) }
    }
}
