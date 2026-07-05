package com.example.thesis

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.*

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter = bluetoothManager.adapter
    private var bluetoothGatt: BluetoothGatt? = null

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState = _connectionState.asStateFlow()

    private val _bpmFlow = MutableSharedFlow<Int>()
    val bpmFlow = _bpmFlow.asSharedFlow()

    private val _dataFlow = MutableSharedFlow<IntArray>()
    val dataFlow = _dataFlow.asSharedFlow()
    
    private val _controlFlow = MutableSharedFlow<Byte>()
    val controlFlow = _controlFlow.asSharedFlow()

    private val capturedSamples = mutableListOf<Int>()

    enum class ConnectionState {
        DISCONNECTED, SCANNING, CONNECTING, CONNECTED
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            Log.d("BleManager", "Found device: ${result.device.name} - ${result.device.address}")
            if (result.device.name == "MabuhAI-ECG") {
                stopScan()
                connectToDevice(result.device)
            }
        }
    }

    fun startScan() {
        if (_connectionState.value != ConnectionState.DISCONNECTED) return
        
        _connectionState.value = ConnectionState.SCANNING
        val scanner = bluetoothAdapter.bluetoothLeScanner
        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(Constants.SERVICE_UUID))
            .build()
        scanner.startScan(listOf(filter), android.bluetooth.le.ScanSettings.Builder().build(), scanCallback)
        
        // Timeout after 30 seconds
        Handler(Looper.getMainLooper()).postDelayed({
            if (_connectionState.value == ConnectionState.SCANNING) {
                stopScan()
                _connectionState.value = ConnectionState.DISCONNECTED
            }
        }, 30000)
    }

    fun stopScan() {
        bluetoothAdapter.bluetoothLeScanner?.stopScan(scanCallback)
    }

    private fun connectToDevice(device: BluetoothDevice) {
        _connectionState.value = ConnectionState.CONNECTING
        bluetoothGatt = device.connectGatt(context, false, gattCallback)
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                Log.d("BleManager", "Connected to GATT server.")
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                Log.d("BleManager", "Disconnected from GATT server.")
                _connectionState.value = ConnectionState.DISCONNECTED
                bluetoothGatt = null
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d("BleManager", "Services discovered. Requesting MTU 247")
                gatt.requestMtu(247)
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            Log.d("BleManager", "MTU changed to $mtu")
            _connectionState.value = ConnectionState.CONNECTED
            subscribeToNotifications(gatt)
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            when (characteristic.uuid) {
                Constants.DATA_CHAR_UUID -> {
                    val data = characteristic.value
                    val buffer = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
                    val samples = mutableListOf<Int>()
                    while (buffer.remaining() >= 2) {
                        samples.add(buffer.short.toInt())
                    }
                    synchronized(capturedSamples) {
                        capturedSamples.addAll(samples)
                    }
                }
                Constants.CONTROL_CHAR_UUID -> {
                    val value = characteristic.value[0]
                    if (value == 0x02.toByte()) {
                        synchronized(capturedSamples) {
                            val finalData = capturedSamples.toIntArray()
                            capturedSamples.clear()
                            _dataFlow.tryEmit(finalData)
                        }
                    }
                    _controlFlow.tryEmit(value)
                }
                Constants.BPM_CHAR_UUID -> {
                    val bpm = characteristic.value[0].toInt() and 0xFF
                    _bpmFlow.tryEmit(bpm)
                }
            }
        }
    }

    private fun subscribeToNotifications(gatt: BluetoothGatt) {
        val service = gatt.getService(Constants.SERVICE_UUID) ?: return
        
        val chars = listOf(Constants.DATA_CHAR_UUID, Constants.CONTROL_CHAR_UUID, Constants.BPM_CHAR_UUID)
        
        chars.forEach { uuid ->
            val char = service.getCharacteristic(uuid)
            if (char != null) {
                gatt.setCharacteristicNotification(char, true)
                val descriptor = char.getDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"))
                if (descriptor != null) {
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    gatt.writeDescriptor(descriptor)
                }
            }
        }
    }

    fun startCapture() {
        val gatt = bluetoothGatt ?: return
        val service = gatt.getService(Constants.SERVICE_UUID) ?: return
        val controlChar = service.getCharacteristic(Constants.CONTROL_CHAR_UUID) ?: return
        
        synchronized(capturedSamples) {
            capturedSamples.clear()
        }
        
        controlChar.value = byteArrayOf(0x01)
        gatt.writeCharacteristic(controlChar)
    }
    
    fun disconnect() {
        bluetoothGatt?.disconnect()
    }
}
