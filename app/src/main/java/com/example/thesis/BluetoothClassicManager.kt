package com.example.thesis

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.*

enum class SessionState {
    IDLE, CONNECTING, CAPTURING, UPLOADING, SENT_STOP, ERROR
}

@SuppressLint("MissingPermission")
class BluetoothClassicManager {

    private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private var socket: BluetoothSocket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null
    private var isConnected = false
    private var stopRequested = false
    private var readJob: Job? = null

    private val _sessionState = MutableStateFlow(SessionState.IDLE)
    val sessionState = _sessionState.asStateFlow()

    private val _connectionState = MutableStateFlow(false)
    val connectionState = _connectionState.asStateFlow()

    private val _ecgDataFlow = MutableSharedFlow<Int>(replay = 0, extraBufferCapacity = 500)
    val ecgDataFlow = _ecgDataFlow.asSharedFlow()

    private val _ppgDataFlow = MutableSharedFlow<Int>(replay = 0, extraBufferCapacity = 10)
    val ppgDataFlow = _ppgDataFlow.asSharedFlow()

    fun updateState(state: SessionState) {
        _sessionState.value = state
    }

    fun connect(device: BluetoothDevice, onResult: (Boolean) -> Unit) {
        stopRequested = false
        updateState(SessionState.CONNECTING)
        
        // Cancel any existing read job before starting a new one
        readJob?.cancel()
        
        readJob = GlobalScope.launch(Dispatchers.IO) {
            try {
                val newSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket = newSocket
                newSocket.connect()
                
                inputStream = newSocket.inputStream
                outputStream = newSocket.outputStream
                isConnected = true
                _connectionState.value = true
                
                withContext(Dispatchers.Main) {
                    onResult(true)
                }
                
                // ESP32 starts streaming immediately on connection
                updateState(SessionState.CAPTURING)
                startReading()
            } catch (e: IOException) {
                Log.e("BTManager", "Connection failed", e)
                updateState(SessionState.ERROR)
                withContext(Dispatchers.Main) {
                    onResult(false)
                }
                disconnect()
            }
        }
    }

    private suspend fun startReading() {
        val reader = inputStream?.bufferedReader() ?: return
        try {
            while (isConnected) {
                val line = withContext(Dispatchers.IO) {
                    reader.readLine()
                } ?: break
                parseLine(line)
            }
        } catch (e: IOException) {
            if (!stopRequested) {
                Log.e("BTManager", "Read error", e)
                updateState(SessionState.ERROR)
            } else {
                Log.d("BTManager", "Expected disconnect after STOP command")
            }
        } finally {
            disconnect()
        }
    }

    private fun parseLine(line: String) {
        try {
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

    suspend fun sendStop() {
        stopRequested = true
        updateState(SessionState.SENT_STOP)
        withContext(Dispatchers.IO) {
            try {
                outputStream?.let { 
                    it.write("STOP\n".toByteArray(Charsets.US_ASCII))
                    it.flush()
                }
                Log.d("BTManager", "STOP command sent")
            } catch (e: IOException) {
                Log.e("BTManager", "Failed to send STOP command", e)
            }
        }
    }

    fun disconnect() {
        isConnected = false
        _connectionState.value = false
        
        try {
            outputStream?.close()
        } catch (e: IOException) {
            Log.e("BTManager", "Error closing output stream", e)
        }
        
        try {
            inputStream?.close()
        } catch (e: IOException) {
            Log.e("BTManager", "Error closing input stream", e)
        }
        
        try {
            socket?.close()
        } catch (e: IOException) {
            Log.e("BTManager", "Error closing socket", e)
        }
        
        socket = null
        inputStream = null
        outputStream = null
        
        // Transition to IDLE if not in error state
        if (_sessionState.value != SessionState.ERROR) {
            updateState(SessionState.IDLE)
        }
        
        readJob?.cancel()
    }
}
