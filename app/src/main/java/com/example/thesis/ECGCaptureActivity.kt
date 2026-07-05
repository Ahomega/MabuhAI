package com.example.thesis

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ECGCaptureActivity : AppCompatActivity() {

    private lateinit var viewModel: ECGViewModel
    private lateinit var tvStatus: TextView
    private lateinit var tvBpm: TextView
    private lateinit var tvLog: TextView
    private lateinit var btnScan: Button
    private lateinit var btnCapture: Button
    private lateinit var progressBar: ProgressBar

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val allGranted = permissions.entries.all { it.value }
        if (allGranted) {
            viewModel.startScan()
        } else {
            Toast.makeText(this, "Permissions denied", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ecg_capture)

        tvStatus = findViewById(R.id.tvStatus)
        tvBpm = findViewById(R.id.tvBpm)
        tvLog = findViewById(R.id.tvLog)
        btnScan = findViewById(R.id.btnScan)
        btnCapture = findViewById(R.id.btnCapture)
        progressBar = findViewById(R.id.progressBar)

        val bleManager = BleManager(applicationContext)
        viewModel = ViewModelProvider(this, object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return ECGViewModel(bleManager) as T
            }
        })[ECGViewModel::class.java]

        btnScan.setOnClickListener {
            checkPermissionsAndScan()
        }

        btnCapture.setOnClickListener {
            viewModel.startCapture()
        }

        observeViewModel()
    }

    private fun checkPermissionsAndScan() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            permissions.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            viewModel.startScan()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            viewModel.status.collectLatest { status ->
                tvStatus.text = "Status: ${status.name}"
                when (status) {
                    ECGViewModel.Status.IDLE -> {
                        btnScan.visibility = View.VISIBLE
                        btnCapture.visibility = View.GONE
                        progressBar.visibility = View.GONE
                    }
                    ECGViewModel.Status.SCANNING -> {
                        btnScan.text = "Scanning..."
                        btnScan.isEnabled = false
                    }
                    ECGViewModel.Status.CONNECTED -> {
                        btnScan.visibility = View.GONE
                        btnCapture.visibility = View.VISIBLE
                        progressBar.visibility = View.GONE
                        tvLog.append("\nConnected to device.")
                    }
                    ECGViewModel.Status.CAPTURING -> {
                        btnCapture.isEnabled = false
                        progressBar.visibility = View.VISIBLE
                        tvLog.append("\nCapturing data...")
                    }
                    ECGViewModel.Status.UPLOADING -> {
                        tvLog.append("\nUploading to server...")
                    }
                    ECGViewModel.Status.DONE -> {
                        tvLog.append("\nUpload successful!")
                        btnCapture.isEnabled = true
                        progressBar.visibility = View.GONE
                        viewModel.reset()
                    }
                    ECGViewModel.Status.ERROR -> {
                        tvLog.append("\nError: ${viewModel.errorMessage.value}")
                        btnCapture.isEnabled = true
                        progressBar.visibility = View.GONE
                    }
                }
            }
        }

        lifecycleScope.launch {
            viewModel.liveBpm.collectLatest { bpm ->
                tvBpm.text = "BPM: $bpm"
            }
        }
    }
}
