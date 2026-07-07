package com.example.thesis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone
import java.util.Locale

class ECGViewModel(private val bleManager: BleManager) : ViewModel() {

    enum class Status {
        IDLE, SCANNING, CONNECTED, CAPTURING, UPLOADING, DONE, ERROR
    }

    private val _status = MutableStateFlow(Status.IDLE)
    val status = _status.asStateFlow()

    private val _liveBpm = MutableStateFlow(0)
    val liveBpm = _liveBpm.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage = _errorMessage.asStateFlow()

    private val database = FirebaseDatabase.getInstance().reference
    private val auth = FirebaseAuth.getInstance()

    init {
        observeBleManager()
    }

    private fun observeBleManager() {
        viewModelScope.launch {
            bleManager.connectionState.collect { state ->
                when (state) {
                    BleManager.ConnectionState.SCANNING -> _status.value = Status.SCANNING
                    BleManager.ConnectionState.CONNECTED -> _status.value = Status.CONNECTED
                    BleManager.ConnectionState.DISCONNECTED -> _status.value = Status.IDLE
                    else -> {}
                }
            }
        }

        viewModelScope.launch {
            bleManager.bpmFlow.collect { bpm ->
                _liveBpm.value = bpm
                saveBpmToFirebase(bpm)
            }
        }

        viewModelScope.launch {
            bleManager.controlFlow.collect { value ->
                if (value == 0x01.toByte()) {
                    _status.value = Status.CAPTURING
                } else if (value == 0x02.toByte()) {
                    // Reassembly complete, waiting for dataFlow
                }
            }
        }

        viewModelScope.launch {
            bleManager.dataFlow.collect { samples ->
                uploadEcgData(samples)
            }
        }
    }

    private fun saveBpmToFirebase(bpm: Int) {
        val uid = auth.currentUser?.uid ?: return
        val vitals = mapOf(
            "bpm" to bpm,
            "updatedAt" to System.currentTimeMillis()
        )
        database.child("users").child(uid).child("vitals").setValue(vitals)

        // Alert if BPM is outside normal range (e.g., < 60 or > 100 at rest)
        if (bpm > 100 || (bpm < 60 && bpm > 0)) {
            val alertMsg = "Abnormal heart rate detected: $bpm BPM"
            NotificationHelper.createDatabaseNotification(
                targetUid = uid,
                title = "Vitals Alert",
                message = alertMsg,
                details = "BPM: $bpm"
            )
        }
    }

    private suspend fun uploadEcgData(samples: IntArray) {
        val uid = auth.currentUser?.uid ?: "anonymous"
        _status.value = Status.UPLOADING
        
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH_mm_ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        val sessionId = sdf.format(Date())

        val request = ECGUploadRequest(
            userId = uid,
            sessionId = sessionId,
            fs = Constants.SAMPLING_RATE,
            values = samples.toList()
        )

        try {
            val response = NetworkModule.ecgService.uploadECG(request)
            if (response.status == "success") {
                _status.value = Status.DONE
            } else {
                _errorMessage.value = response.message ?: "Upload failed"
                _status.value = Status.ERROR
            }
        } catch (e: Exception) {
            _errorMessage.value = e.localizedMessage
            _status.value = Status.ERROR
        }
    }

    fun startScan() {
        bleManager.startScan()
    }

    fun startCapture() {
        bleManager.startCapture()
    }

    fun reset() {
        _status.value = Status.IDLE
        _errorMessage.value = null
    }

    override fun onCleared() {
        super.onCleared()
        bleManager.disconnect()
    }
}
