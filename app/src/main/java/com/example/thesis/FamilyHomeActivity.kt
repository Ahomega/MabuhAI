package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.util.Log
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

class FamilyHomeActivity : AppCompatActivity() {

    private lateinit var tvHeartStatus: TextView
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var ecgChart: LineChart
    private lateinit var db: DatabaseReference
    private lateinit var currentUserUid: String
    private var familyEmail: String? = null
    private lateinit var linkedPatientId: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_family_home)

        // Initialize views
        tvHeartStatus = findViewById(R.id.tvHeartStatus)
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
        db = FirebaseDatabase.getInstance().reference.child("users")
        setupBottomNav()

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
                }
            }
            .addOnFailureListener {
                Log.e("FamilyHomeActivity", "Failed to fetch linked patient ID: ${it.message}")
                Toast.makeText(this, "Failed to fetch linked patient ID.", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadPatientData(patientId: String) {
        val patientRef = db.child(patientId)
        patientRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val name = snapshot.child("name").getValue(String::class.java) ?: "Unknown"
                val patientCode = snapshot.child("patientCode").getValue(String::class.java) ?: "N/A"
                val systolic = snapshot.child("ppg/systolic").getValue(Int::class.java) ?: 0
                val diastolic = snapshot.child("ppg/diastolic").getValue(Int::class.java) ?: 0

                val status = if (systolic in 90..130 && diastolic in 60..90) "NORMAL" else "IRREGULAR"
                tvHeartStatus.text = "STATUS : $status"
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Firebase", "Failed to read patient data: ${error.message}")
            }
        })
    }

    private fun loadLatestECG(patientId: String) {
        val ecgRef = db.child(patientId).child("ecg_readings")
        ecgRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (!snapshot.exists()) {
                    updateECGChart(emptyList())
                    return
                }

                val latestDateNode = snapshot.children.maxByOrNull { it.key.toString() }
                latestDateNode?.let { dateSnap ->
                    val ecgValues = mutableListOf<Entry>()
                    val readings = dateSnap.children.sortedBy { it.key.toString().toLongOrNull() ?: 0L }

                    readings.forEachIndexed { index, timeSnap ->
                        val voltage = timeSnap.child("voltage").getValue(Double::class.java)
                        if (voltage != null) {
                            ecgValues.add(Entry(index.toFloat(), voltage.toFloat()))
                        }
                    }
                    updateECGChart(ecgValues)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Firebase", "Failed to read ECG: ${error.message}")
            }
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
