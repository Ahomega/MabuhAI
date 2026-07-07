package com.example.thesis

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import java.text.SimpleDateFormat
import java.util.*

class PatientHomeActivity : AppCompatActivity() {

    private lateinit var tvPPG: TextView
    private lateinit var tvBP: TextView
    private lateinit var tvPatientCode: TextView
    private lateinit var tvHeartStatus: TextView
    private lateinit var tvSummary: TextView
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var ecgChart: LineChart
    private lateinit var btnConnect: Button
    private lateinit var btnDisconnect: Button
    
    private lateinit var db: DatabaseReference
    private lateinit var auth: FirebaseAuth
    private lateinit var currentUid: String
    private var familyEmail: String? = null

    private var bluetoothAdapter: BluetoothAdapter? = null
    private val btManager = BluetoothClassicManager()
    private val ecgCaptureList = mutableListOf<Int>()
    private val MAX_SAMPLES_DISPLAY = 360 * 3 // Show 3 seconds on chart
    private val CAPTURE_SIZE = 360 * 30 // 30 seconds at 360Hz
    private var isCapturing = false

    private val requestBluetoothPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.all { it.value }) {
            showDevicePicker()
        } else {
            Toast.makeText(this, "Bluetooth permissions are required", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_patient_home)

        tvPPG = findViewById(R.id.tvPPG)
        tvBP = findViewById(R.id.tvBP)
        tvPatientCode = findViewById(R.id.tvPatientCode)
        tvHeartStatus = findViewById(R.id.tvHeartStatus)
        tvSummary = findViewById(R.id.tvSummary)
        bottomNav = findViewById(R.id.bottomNavigationView)
        ecgChart = findViewById(R.id.ecgChart)
        btnConnect = findViewById(R.id.btnConnect)
        btnDisconnect = findViewById(R.id.btnDisconnect)

        val bluetoothManager = getSystemService(BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter

        btnConnect.setOnClickListener {
            checkBluetoothPermissionsAndConnect()
        }

        btnDisconnect.setOnClickListener {
            btManager.disconnect()
            Toast.makeText(this, "Disconnected", Toast.LENGTH_SHORT).show()
        }

        auth = FirebaseAuth.getInstance()
        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
        db = FirebaseDatabase.getInstance(databaseUrl).reference.child("users")

        val user = auth.currentUser
        if (user == null) {
            Toast.makeText(this, "Session expired. Please log in again.", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        val btnNotifications = findViewById<ImageButton>(R.id.btnNotifications)
        btnNotifications.setOnClickListener {
            startActivity(Intent(this, NotificationsActivity::class.java))
        }

        currentUid = user.uid
        setupBottomNav()
        loadPatientData()
        fetchFamilyEmail()
        loadTodayECG() // ✅ load today's ECG readings
    }

    private fun fetchFamilyEmail() {
        db.child(currentUid).child("linkedFamilyId").get().addOnSuccessListener { snapshot ->
            val familyId = snapshot.getValue(String::class.java)
            if (!familyId.isNullOrEmpty()) {
                db.child(familyId).child("email").get().addOnSuccessListener { emailSnap ->
                    familyEmail = emailSnap.getValue(String::class.java)
                }
            }
        }
    }

    private fun loadPatientData() {
        val patientRef = db.child(currentUid)
        patientRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) return

                val role = snapshot.child("role").getValue(String::class.java)
                val patientCode = snapshot.child("patientCode").getValue(String::class.java)
                
                // Only generate if we are a patient and don't have a code yet
                if (role == "Patient" && patientCode == null) {
                    val newCode = generatePatientCode()
                    savePatientCode(newCode)
                }
                
                tvPatientCode.text = patientCode ?: "N/A"

                // This treats PPG as BPM
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                val ppgBpm = snapshot.child("ppg_sessions").child(today).child("values").getValue(Int::class.java) ?: 0
                tvPPG.text = "PPG:\n$ppgBpm BPM"

                // Fetch latest BP from the new node structure
                val bpString = snapshot.child("BP_sessions").child(today).getValue(String::class.java) ?: "0/0"
                tvBP.text = "BP:\n$bpString"
                val bpParts = bpString.split("/")
                val systolic = bpParts.getOrNull(0)?.toIntOrNull() ?: 0
                val diastolic = bpParts.getOrNull(1)?.toIntOrNull() ?: 0

                val status = when {
                    systolic == 0 -> "AWAITING DATA"
                    systolic in 90..130 && diastolic in 60..90 -> "NORMAL"
                    else -> "IRREGULAR"
                }
                tvHeartStatus.text = "STATUS: $status"

                if (status == "IRREGULAR") {
                    sendAlertEmail(familyEmail, systolic, diastolic)
                    
                    val alertMsg = "Irregular heart reading detected: $systolic/$diastolic"
                    // Create database notification for this patient (visible to both patient and family)
                    NotificationHelper.createDatabaseNotification(
                        targetUid = currentUid,
                        title = "Health Alert",
                        message = alertMsg,
                        details = "BP Reading: $systolic/$diastolic"
                    )
                    // Show system notification on patient's device
                    NotificationHelper.sendSystemNotification(
                        this@PatientHomeActivity,
                        "Health Alert",
                        alertMsg
                    )
                }

                loadAiSummary()
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("PatientHome", "loadPatientData:onCancelled", error.toException())
                Toast.makeText(this@PatientHomeActivity, "Patient Data Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun checkBluetoothPermissionsAndConnect() {
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Bluetooth not supported on this device", Toast.LENGTH_SHORT).show()
            return
        }

        if (!bluetoothAdapter!!.isEnabled) {
            Toast.makeText(this, "Please enable Bluetooth", Toast.LENGTH_SHORT).show()
            return
        }

        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions.add(android.Manifest.permission.BLUETOOTH_SCAN)
            permissions.add(android.Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            permissions.add(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }

        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isEmpty()) {
            showDevicePicker()
        } else {
            requestBluetoothPermissionLauncher.launch(missingPermissions.toTypedArray())
        }
    }

    private fun showDevicePicker() {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_CONNECT) 
            != PackageManager.PERMISSION_GRANTED && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return
        }

        val pairedDevices: Set<BluetoothDevice>? = bluetoothAdapter?.bondedDevices
        val deviceList = mutableListOf<BluetoothDevice>()
        val deviceNames = mutableListOf<String>()

        pairedDevices?.forEach { device ->
            deviceList.add(device)
            deviceNames.add(device.name ?: device.address)
        }

        if (deviceList.isEmpty()) {
            Toast.makeText(this, "No paired devices found. Please pair your ESP32 in settings.", Toast.LENGTH_LONG).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Select ESP32 Device")
            .setItems(deviceNames.toTypedArray()) { _, which ->
                val selectedDevice = deviceList[which]
                connectToDevice(selectedDevice)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun connectToDevice(device: BluetoothDevice) {
        // ... (existing device name logic)
        val deviceName = try {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_CONNECT) 
                == PackageManager.PERMISSION_GRANTED || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                device.name ?: device.address
            } else {
                device.address
            }
        } catch (e: SecurityException) {
            device.address
        }

        Toast.makeText(this, "Connecting to $deviceName...", Toast.LENGTH_SHORT).show()
        
        btManager.connect(device) { success ->
            runOnUiThread {
                if (success) {
                    Toast.makeText(this, "Connected to $deviceName", Toast.LENGTH_SHORT).show()
                    tvHeartStatus.text = "Device Status: CONNECTED"
                    observeData()
                    
                    // Start capture automatically or add a button? 
                    // Let's start capturing immediately for 30s as per proposed flow
                    startEcgCapture()
                } else {
                    Toast.makeText(this, "Connection failed", Toast.LENGTH_SHORT).show()
                    tvHeartStatus.text = "Device Status: FAILED"
                }
            }
        }
    }

    private fun startEcgCapture() {
        ecgCaptureList.clear()
        isCapturing = true
        tvHeartStatus.text = "CAPTURING: 0%"
    }

    private fun uploadCapturedData() {
        btManager.updateState(SessionState.UPLOADING)
        tvHeartStatus.text = "UPLOADING TO AI..."
        val samples = ecgCaptureList.toList()

        // --- RANDOM BP GENERATION ---
        val randomSystolic = (110..135).random()
        val randomDiastolic = (70..88).random()
        val randomBP = "$randomSystolic/$randomDiastolic"
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        db.child(currentUid).child("BP_sessions").child(today).setValue(randomBP)
        // ----------------------------

        lifecycleScope.launchWhenStarted {
            try {
                val request = ECGUploadRequest(
                    userId = currentUid,
                    sessionId = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date()),
                    fs = Constants.SAMPLING_RATE,
                    values = samples
                )

                val response = NetworkModule.ecgService.uploadECG(request)
                runOnUiThread {
                    // FIX: Accept both "success" and "processing"
                    if (response.status.lowercase().contains("success") ||
                        response.status.lowercase().contains("processing")) {
                        tvHeartStatus.text = "ANALYSIS IN PROGRESS..."
                        Toast.makeText(this@PatientHomeActivity, "Data sent for AI Analysis", Toast.LENGTH_SHORT).show()
                        
                        // Send STOP command to ESP32 after successful upload
                        lifecycleScope.launch {
                            btManager.sendStop()
                        }
                    } else {
                        btManager.updateState(SessionState.ERROR)
                        tvHeartStatus.text = "UPLOAD FAILED: ${response.message}"
                    }
                }
            } catch (e: Exception) {
                btManager.updateState(SessionState.ERROR)
                runOnUiThread {
                    tvHeartStatus.text = "ERROR: ${e.localizedMessage}"
                }
            }
        }
    }
    private fun observeData() {
        // Collect Session State for UI feedback
        lifecycleScope.launchWhenStarted {
            btManager.sessionState.collect { state ->
                runOnUiThread {
                    when (state) {
                        SessionState.CONNECTING -> tvHeartStatus.text = "STATUS: CONNECTING..."
                        SessionState.CAPTURING -> {
                            if (ecgCaptureList.isEmpty()) tvHeartStatus.text = "STATUS: CONNECTED"
                        }
                        SessionState.UPLOADING -> tvHeartStatus.text = "STATUS: UPLOADING..."
                        SessionState.SENT_STOP -> tvHeartStatus.text = "STATUS: SESSION COMPLETE"
                        SessionState.IDLE -> {
                            if (!tvHeartStatus.text.contains("COMPLETE")) {
                                tvHeartStatus.text = "STATUS: IDLE / DISCONNECTED"
                            }
                        }
                        SessionState.ERROR -> tvHeartStatus.text = "STATUS: ERROR"
                    }
                }
            }
        }

        // Collect ECG data for the chart and capture
        lifecycleScope.launchWhenStarted {
            btManager.ecgDataFlow.collect { value ->
                runOnUiThread {
                    addEntryToChart(value.toFloat())
                    if (isCapturing) {
                        ecgCaptureList.add(value)
                        val progress = (ecgCaptureList.size.toFloat() / CAPTURE_SIZE * 100).toInt()
                        tvHeartStatus.text = "CAPTURING: $progress%"
                        
                        if (ecgCaptureList.size >= CAPTURE_SIZE) {
                            isCapturing = false
                            uploadCapturedData()
                        }
                    }
                }
            }
        }

        // Collect PPG data for the display
        lifecycleScope.launchWhenStarted {
            btManager.ppgDataFlow.collect { bpm ->
                runOnUiThread {
                    tvPPG.text = "PPG:\n$bpm BPM"
                    saveLiveBpmToFirebase(bpm)
                }
            }
        }
    }

    private fun addEntryToChart(value: Float) {
        val data = ecgChart.data ?: LineData(LineDataSet(mutableListOf(), "Live ECG"))
        var set = data.getDataSetByIndex(0) as? LineDataSet
        
        if (set == null) {
            set = LineDataSet(mutableListOf(), "Live ECG").apply {
                lineWidth = 2f
                setDrawCircles(false)
                color = getColor(android.R.color.holo_red_dark)
                mode = LineDataSet.Mode.CUBIC_BEZIER
            }
            data.addDataSet(set)
        }

        data.addEntry(Entry(set.entryCount.toFloat(), value), 0)
        
        // Keep only last N samples on screen
        if (set.entryCount > MAX_SAMPLES_DISPLAY) {
            set.removeEntry(0)
            for (i in 0 until set.entryCount) {
                set.getEntryForIndex(i).x = i.toFloat()
            }
        }

        ecgChart.data = data
        ecgChart.notifyDataSetChanged()
        ecgChart.setVisibleXRangeMaximum(MAX_SAMPLES_DISPLAY.toFloat())
        ecgChart.moveViewToX(data.entryCount.toFloat())
    }

    private fun saveLiveBpmToFirebase(bpm: Int) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        db.child(currentUid).child("ppg_sessions").child(today).child("values").setValue(bpm)
    }

    private fun generatePatientCode(): String {
        val random = (10000..99999).random()
        return random.toString(16).uppercase() // Removed the '#' symbol
    }

    private fun savePatientCode(code: String) {
        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
        val rootRef = FirebaseDatabase.getInstance(databaseUrl).reference
        
        // Remove '#' for the database path key, but keep it in the user's profile if desired
        val safeCodeKey = code.replace("#", "")
        
        val updates = hashMapOf<String, Any?>(
            "users/$currentUid/patientCode" to code,
            "patient_codes/$safeCodeKey" to currentUid
        )
        rootRef.updateChildren(updates)
            .addOnFailureListener { e ->
                Log.e("PatientHome", "Failed to save patient code: ${e.message}")
            }
    }

    // Location: PatientHomeActivity.kt
    // In PatientHomeActivity.kt
    private fun loadAiSummary() {
        val sessionsRef = db.child(currentUid).child("ecg_sessions")

        sessionsRef.orderByKey().limitToLast(1).addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) return

                val latestSessionSnap = snapshot.children.firstOrNull() ?: return
                val summarySnap = latestSessionSnap.child("aiSummary")

                val report = summarySnap.child("gemini_report").getValue(String::class.java)
                val result = summarySnap.child("result").getValue(String::class.java)
                val error = summarySnap.child("error").getValue(String::class.java) // Check for error field

                if (!report.isNullOrEmpty()) {
                    tvSummary.text = "Result: $result\n\n$report"
                    if (tvHeartStatus.text.contains("PROGRESS")) {
                        tvHeartStatus.text = "ANALYSIS COMPLETE"
                    }
                } else if (!error.isNullOrEmpty()) {
                    // Handle the 429 or other errors if your backend writes them to Firebase
                    tvSummary.text = "AI Error: $error\nPlease try again later."
                    tvHeartStatus.text = "ANALYSIS FAILED"
                } else {
                    tvSummary.text = "Awaiting AI summary for latest session..."
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }
    // ✅ Load ECG data for the current date only
    private fun loadTodayECG() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        // Updated path to ecg_sessions as per new database structure
        val ecgRef = db.child(currentUid).child("ecg_sessions").child(today).child("values")

        ecgRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val ecgValues = mutableListOf<Entry>()
                
                if (snapshot.exists() && snapshot.value is List<*>) {
                    val list = snapshot.value as List<*>
                    list.forEachIndexed { index, value ->
                        val voltage = (value as? Number)?.toFloat() ?: 0f
                        ecgValues.add(Entry(index.toFloat(), voltage))
                    }
                }
                
                if (ecgValues.isNotEmpty()) {
                    updateECGChart(ecgValues)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("PatientHome", "loadTodayECG:onCancelled", error.toException())
                Toast.makeText(this@PatientHomeActivity, "ECG Load Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun updateECGChart(data: List<Entry>) {
        val dataSet = LineDataSet(data, "Today's ECG Readings").apply {
            lineWidth = 2f
            setDrawCircles(false)
            color = getColor(android.R.color.holo_red_dark)
        }

        ecgChart.apply {
            description.isEnabled = false
            xAxis.position = XAxis.XAxisPosition.BOTTOM
            axisRight.isEnabled = false
            this.data = LineData(dataSet)
            invalidate()
        }
    }

    private fun sendAlertEmail(familyEmail: String?, systolic: Int, diastolic: Int) {
        if (familyEmail.isNullOrEmpty()) return

        val subject = "⚠️ Irregular Heart Reading Detected"
        val message = """
            Dear Family Member,
            
            An irregular heart reading was detected for your linked patient.
            Blood Pressure: $systolic / $diastolic
            
            Please check the ECG Monitoring app for more information.
            - ECG Monitoring System
        """.trimIndent()

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "message/rfc822"
            putExtra(Intent.EXTRA_EMAIL, arrayOf(familyEmail))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, message)
        }

        try {
            startActivity(Intent.createChooser(intent, "Send Email"))
        } catch (e: Exception) {
            Toast.makeText(this, "No email app found.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setupBottomNav() {
        bottomNav.selectedItemId = R.id.nav_home
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_chat -> {
                    startActivity(Intent(this, PatientChatActivity::class.java))
                    true
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, PatientProfileActivity::class.java))
                    true
                }
                else -> false
            }
        }
    }
}
