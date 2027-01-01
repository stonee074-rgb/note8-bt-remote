package com.note8.btremote

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.MotionEvent
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.note8.btremote.databinding.ActivityMainBinding
import com.note8.btremote.hid.HidController
import com.note8.btremote.hid.HidKeyCodes
import com.note8.btremote.rfcomm.RfcommClient
import kotlin.math.abs

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var btAdapter: BluetoothAdapter? = null
    private lateinit var hidController: HidController
    private lateinit var rfcommClient: RfcommClient
    private val pairedDevices = mutableListOf<BluetoothDevice>()

    private var lastX = 0f
    private var lastY = 0f
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var moved = false
    private var lastScrollY = 0f
    private var lastMoveSentMs = 0L

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        if (allGranted) {
            initBluetooth()
        } else {
            appendLog("블루투스 권한이 필요합니다. 설정에서 허용해 주세요.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        btAdapter = btManager.adapter

        hidController = HidController(this, btAdapter) { msg ->
            binding.tvStatus.text = msg
            appendLog("[HID] $msg")
        }
        rfcommClient = RfcommClient(
            onStatus = { msg ->
                binding.tvStatus.text = msg
                appendLog("[SPP] $msg")
            },
            onResponse = { msg ->
                appendLog("[PC 응답] $msg")
            }
        )

        setupButtons()
        setupTouchpad()
        checkPermissionsAndStart()
    }

    private fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    private fun checkPermissionsAndStart() {
        val missing = requiredPermissions().filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            initBluetooth()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    @SuppressLint("MissingPermission")
    private fun initBluetooth() {
        val adapter = btAdapter
        if (adapter == null) {
            binding.tvStatus.text = "블루투스를 지원하지 않는 기기입니다."
            return
        }
        if (!adapter.isEnabled) {
            startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            appendLog("블루투스를 켠 뒤 '목록 갱신'을 눌러 주세요.")
            return
        }
        loadPairedDevices()
        hidController.start()
    }

    @SuppressLint("MissingPermission")
    private fun loadPairedDevices() {
        pairedDevices.clear()
        val bonded = btAdapter?.bondedDevices.orEmpty()
        pairedDevices.addAll(bonded.sortedBy { it.name ?: it.address })
        val labels = if (pairedDevices.isEmpty()) {
            listOf("페어링된 기기 없음 (시스템 설정에서 먼저 페어링)")
        } else {
            pairedDevices.map { "${it.name ?: "알 수 없음"} (${it.address})" }
        }
        binding.spinnerDevices.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            labels
        )
    }

    private fun selectedDevice(): BluetoothDevice? {
        val idx = binding.spinnerDevices.selectedItemPosition
        return pairedDevices.getOrNull(idx)
    }

    private fun setupButtons() {
        binding.btnRefresh.setOnClickListener {
            loadPairedDevices()
            appendLog("페어링 목록을 갱신했습니다.")
        }

        binding.btnConnectHid.setOnClickListener {
            val device = selectedDevice() ?: run {
                toast("먼저 PC와 블루투스 페어링을 완료하세요.")
                return@setOnClickListener
            }
            hidController.connect(device)
        }

        binding.btnConnectSpp.setOnClickListener {
            val device = selectedDevice() ?: run {
                toast("먼저 PC와 블루투스 페어링을 완료하세요.")
                return@setOnClickListener
            }
            rfcommClient.connect(device)
        }

        // 마우스 버튼
        binding.btnLeftClick.setOnClickListener { hidController.clickMouse(0x01) }
        binding.btnRightClick.setOnClickListener { hidController.clickMouse(0x02) }
        binding.btnMiddleClick.setOnClickListener { hidController.clickMouse(0x04) }

        // HID 텍스트/특수키
        binding.btnSendText.setOnClickListener {
            val text = binding.etHidText.text.toString()
            if (text.isNotEmpty()) {
                hidController.sendText(text)
                binding.etHidText.text?.clear()
            }
        }
        binding.btnKeyEsc.setOnClickListener { hidController.sendKey(HidKeyCodes.MOD_NONE, HidKeyCodes.KEY_ESC) }
        binding.btnKeyBack.setOnClickListener { hidController.sendKey(HidKeyCodes.MOD_NONE, HidKeyCodes.KEY_BACKSPACE) }
        binding.btnKeyEnter.setOnClickListener { hidController.sendKey(HidKeyCodes.MOD_NONE, HidKeyCodes.KEY_ENTER) }
        binding.btnKeyAltTab.setOnClickListener { hidController.sendKey(HidKeyCodes.MOD_LALT, HidKeyCodes.KEY_TAB) }

        // 미디어 제어 (HID Consumer Control)
        binding.btnMediaPrev.setOnClickListener { hidController.sendMediaKey(HidKeyCodes.MEDIA_PREV) }
        binding.btnMediaPlay.setOnClickListener { hidController.sendMediaKey(HidKeyCodes.MEDIA_PLAY_PAUSE) }
        binding.btnMediaNext.setOnClickListener { hidController.sendMediaKey(HidKeyCodes.MEDIA_NEXT) }
        binding.btnVolDown.setOnClickListener {
            if (hidController.isConnected()) hidController.sendMediaKey(HidKeyCodes.MEDIA_VOL_DOWN)
            else sendSpp("vol_down")
        }
        binding.btnVolMute.setOnClickListener {
            if (hidController.isConnected()) hidController.sendMediaKey(HidKeyCodes.MEDIA_MUTE)
            else sendSpp("vol_mute")
        }
        binding.btnVolUp.setOnClickListener {
            if (hidController.isConnected()) hidController.sendMediaKey(HidKeyCodes.MEDIA_VOL_UP)
            else sendSpp("vol_up")
        }

        // RFCOMM(SPP) 커맨드
        binding.btnCmdLock.setOnClickListener { sendSpp("lock") }
        binding.btnCmdSleep.setOnClickListener { sendSpp("sleep") }
        binding.btnCmdScreenshot.setOnClickListener { sendSpp("screenshot") }
        binding.btnCmdBrowser.setOnClickListener { sendSpp("browser") }
        binding.btnSendCustom.setOnClickListener {
            val customKey = binding.etCustomCmd.text.toString().trim()
            if (customKey.isEmpty()) {
                toast("허용된 사용자 지정 키 이름을 입력하세요.")
                return@setOnClickListener
            }
            sendSpp("custom", customKey)
        }
    }

    private fun sendSpp(cmd: String, arg: String = "") {
        val token = binding.etToken.text.toString().trim()
        rfcommClient.sendCommand(cmd, token, arg)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchpad() {
        binding.touchpadView.setOnTouchListener { view, event ->
            view.parent?.requestDisallowInterceptTouchEvent(true)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = event.x
                    lastY = event.y
                    downX = event.x
                    downY = event.y
                    downTime = System.currentTimeMillis()
                    moved = false
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (event.pointerCount == 2) {
                        lastScrollY = (event.getY(0) + event.getY(1)) / 2f
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    val now = System.currentTimeMillis()
                    if (event.pointerCount == 2) {
                        val avgY = (event.getY(0) + event.getY(1)) / 2f
                        val dy = ((avgY - lastScrollY) / 14f).toInt()
                        if (dy != 0 && now - lastMoveSentMs >= 20L) {
                            hidController.sendMouse(0, 0, 0, -dy)
                            lastScrollY = avgY
                            lastMoveSentMs = now
                        }
                        moved = true
                    } else if (event.pointerCount == 1) {
                        val dx = ((event.x - lastX) * 1.45f).toInt()
                        val dy = ((event.y - lastY) * 1.45f).toInt()
                        if (abs(event.x - downX) > 10f || abs(event.y - downY) > 10f) {
                            moved = true
                        }
                        if ((dx != 0 || dy != 0) && now - lastMoveSentMs >= 12L) {
                            hidController.sendMouse(0, dx, dy, 0)
                            lastX = event.x
                            lastY = event.y
                            lastMoveSentMs = now
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    val elapsed = System.currentTimeMillis() - downTime
                    if (!moved && elapsed < 220L) {
                        hidController.clickMouse(0x01)
                    }
                }
            }
            true
        }
    }

    private fun appendLog(line: String) {
        val current = binding.tvLog.text.toString()
        val lines = (current.lines().takeLast(5) + line).joinToString("\n")
        binding.tvLog.text = lines
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        hidController.release()
        rfcommClient.release()
        super.onDestroy()
    }
}
