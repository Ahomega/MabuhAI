package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.utils.Utils
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class FamilyHomeActivity : AppCompatActivity() {

    private lateinit var tvHeartStatus: TextView
    private lateinit var tvDescription: TextView
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var ecgChart: LineChart
    private lateinit var db: DatabaseReference
    private lateinit var currentUserUid: String
    private var familyEmail: String? = null
    private lateinit var linkedPatientId: String

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            Toast.makeText(this, "Notification permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_family_home)

        checkNotificationPermission()
        
        // Initialize views
        tvHeartStatus = findViewById(R.id.tvHeartStatus)
        tvDescription = findViewById(R.id.tvDescription)
        bottomNav = findViewById(R.id.bottomNavigationView)
        ecgChart = findViewById(R.id.ecgChart)

        // Initialize MPAndroidChart utils
        Utils.init(this)

        // Check if user is logged in
        val firebaseUser = FirebaseAuth.getInstance().currentUser
        if (firebaseUser == null) {
            Toast.makeText(this, "Session expired. Please log in again.", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        currentUserUid = firebaseUser.uid
        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
        db = FirebaseDatabase.getInstance(databaseUrl).reference.child("users")
        setupBottomNav()

        findViewById<ImageButton>(R.id.btnNotifications).setOnClickListener {
            startActivity(Intent(this, NotificationsActivity::class.java))
        }

        Log.d("FamilyHomeActivity", "Current user UID: $currentUserUid")

        // Step 1: Fetch family user's email
        db.child(currentUserUid).child("email").get()
            .addOnSuccessListener { snapshot ->
                familyEmail = snapshot.getValue(String::class.java)
                Log.d("FamilyHomeActivity", "Family email: $familyEmail")

                if (familyEmail == null) {
                    Toast.makeText(this, "No email found for family account.", Toast.LENGTH_SHORT).show()
                }
            }

        // Step 2: Fetch linked patient ID
        db.child(currentUserUid).child("linkedPatientId").get()
            .addOnSuccessListener { snapshot ->
                linkedPatientId = snapshot.getValue(String::class.java) ?: ""
                Log.d("FamilyHomeActivity", "Linked patient ID: $linkedPatientId")

                if (linkedPatientId.isEmpty()) {
                    Toast.makeText(this, "No linked patient found.", Toast.LENGTH_LONG).show()
                } else {
                    loadPatientData(linkedPatientId)
                    loadLatestECG(linkedPatientId)
                    loadAiSummary(linkedPatientId)
                }
            }
            .addOnFailureListener {
                Log.e("FamilyHomeActivity", "Failed to fetch linked patient ID: ${it.message}")
                Toast.makeText(this, "Failed to fetch linked patient ID.", Toast.LENGTH_SHORT).show()
            }
    }

    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun loadPatientData(patientId: String) {
        val patientRef = db.child(patientId)
        patientRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                // Find the latest BP session available instead of just today
                val bpSessions = snapshot.child("BP_sessions")
                val latestBpSnap = bpSessions.children.maxByOrNull { it.key.toString() }
                
                val bpString = latestBpSnap?.getValue(String::class.java) ?: "0/0"
                val bpParts = bpString.split("/")
                val systolic = bpParts.getOrNull(0)?.toIntOrNull() ?: 0
                val diastolic = bpParts.getOrNull(1)?.toIntOrNull() ?: 0

                val status = when {
                    systolic == 0 -> "AWAITING DATA"
                    systolic in 90..130 && diastolic in 60..90 -> "NORMAL"
                    else -> "IRREGULAR"
                }
                
                val dateLabel = latestBpSnap?.key ?: "N/A"
                tvHeartStatus.text = "STATUS : $status ($dateLabel)"

                if (status == "IRREGULAR") {
                    NotificationHelper.sendSystemNotification(
                        this@FamilyHomeActivity,
                        "Patient Health Alert",
                        "Irregular reading detected for your linked patient: $systolic/$diastolic"
                    )
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("FamilyHome", "loadPatientData:onCancelled ${error.message} - ${error.details}")
                if (error.code == DatabaseError.PERMISSION_DENIED) {
                    tvHeartStatus.text = "STATUS : PERMISSION DENIED"
                }
                Toast.makeText(this@FamilyHomeActivity, "Patient Data Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun loadLatestECG(patientId: String) {
        // Updated to ecg_sessions
        val ecgRef = db.child(patientId).child("ecg_sessions")
        ecgRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    updateECGChart(emptyList())
                    return
                }

                val latestDateNode = snapshot.children.maxByOrNull { it.key.toString() }
                latestDateNode?.let { dateSnap ->
                    val ecgValues = mutableListOf<Entry>()
                    val valuesSnap = dateSnap.child("values")
                    
                    if (valuesSnap.exists() && valuesSnap.value is List<*>) {
                        val list = valuesSnap.value as List<*>
                        list.forEachIndexed { index, value ->
                            val voltage = (value as? Number)?.toFloat() ?: 0f
                            ecgValues.add(Entry(index.toFloat(), voltage))
                        }
                    }
                    updateECGChart(ecgValues)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("FamilyHome", "loadLatestECG:onCancelled", error.toException())
                Toast.makeText(this@FamilyHomeActivity, "ECG Load Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun loadAiSummary(patientId: String) {
        // Change to look for the latest ecg_session's summary
        val ecgRef = db.child(patientId).child("ecg_sessions")
        ecgRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val latestSessionSnap = snapshot.children.maxByOrNull { it.key.toString() }
                val summarySnap = latestSessionSnap?.child("aiSummary")
                
                val report = summarySnap?.child("gemini_report")?.getValue(String::class.java)
                val result = summarySnap?.child("result")?.getValue(String::class.java)

                if (!report.isNullOrEmpty()) {
                    val dateLabel = latestSessionSnap?.key ?: ""
                    val fullSummary = if (!result.isNullOrEmpty()) {
                        "Date: $dateLabel\nResult: $result\n\n$report"
                    } else {
                        "Date: $dateLabel\n\n$report"
                    }
                    tvDescription.text = fullSummary
                } else {
                    tvDescription.text = "Awaiting AI summary for latest session..."
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun updateECGChart(data: List<Entry>) {
        if (!::ecgChart.isInitialized) {
            Log.e("FamilyHomeActivity", "ecgChart not initialized, skipping update.")
            return
        }

        val dataSet = LineDataSet(data, "ECG Reading").apply {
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

    private fun setupBottomNav() {
        bottomNav.selectedItemId = R.id.nav_home
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_chat -> {
                    startActivity(Intent(this, FamilyChatActivity::class.java))
                    true
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, FamilyProfileActivity::class.java))
                    true
                }
                else -> false
            }
        }
    }
}
