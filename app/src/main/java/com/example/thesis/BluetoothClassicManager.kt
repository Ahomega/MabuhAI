package com.example.thesis

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.util.*

@SuppressLint("MissingPermission")
class BluetoothClassicManager {

    private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var isConnected = false

    private val _connectionState = MutableStateFlow(false)
    val connectionState = _connectionState.asStateFlow()

    private val _ecgDataFlow = MutableSharedFlow<Int>(replay = 0, extraBufferCapacity = 500)
    val ecgDataFlow = _ecgDataFlow.asSharedFlow()

    private val _ppgDataFlow = MutableSharedFlow<Int>(replay = 0, extraBufferCapacity = 10)
    val ppgDataFlow = _ppgDataFlow.asSharedFlow()

    fun connect(device: BluetoothDevice, onResult: (Boolean) -> Unit) {
        GlobalScope.launch(Dispatchers.IO) {
            try {
                socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket?.connect()
                inputStream = socket?.inputStream
                isConnected = true
                _connectionState.value = true
                onResult(true)
                startReading()
            } catch (e: IOException) {
                Log.e("BTManager", "Connection failed", e)
                onResult(false)
                disconnect()
            }
        }
    }

    private fun startReading() {
        val reader = inputStream?.bufferedReader() ?: return
        try {
            while (isConnected) {
                val line = reader.readLine() ?: break
                parseLine(line)
            }
        } catch (e: IOException) {
            Log.e("BTManager", "Read error", e)
            disconnect()
        }
    }

    private fun parseLine(line: String) {
        try {
            // Expected format E:value or P:value
            if (line.startsWith("E:")) {
                val value = line.substring(2).trim().toInt()
                _ecgDataFlow.tryEmit(value)
            } else if (line.startsWith("P:")) {
                val value = line.substring(2).trim().toInt()
                _ppgDataFlow.tryEmit(value)
            }
        } catch (e: Exception) {
            // Skip malformed lines
        }
    }

    fun disconnect() {
        isConnected = false
        _connectionState.value = false
        try {
            socket?.close()
        } catch (e: IOException) {
            Log.e("BTManager", "Close error", e)
        }
        socket = null
        inputStream = null
    }
}
