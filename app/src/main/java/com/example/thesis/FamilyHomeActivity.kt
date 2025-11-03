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
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class FamilyHomeActivity : AppCompatActivity() {

    private lateinit var tvPatientName: TextView
    private lateinit var tvPatientCode: TextView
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

        tvPatientName = findViewById(R.id.tvPatientName)
        tvPatientCode = findViewById(R.id.tvPatientCode)
        tvHeartStatus = findViewById(R.id.tvHeartStatus)
        bottomNav = findViewById(R.id.bottomNavigationView)
        ecgChart = findViewById(R.id.ecgChart)

        currentUserUid = FirebaseAuth.getInstance().currentUser!!.uid
        db = FirebaseDatabase.getInstance().reference.child("users")

        setupBottomNav()

        // Step 1: Fetch family user's email
        db.child(currentUserUid).child("email").get()
            .addOnSuccessListener { snapshot ->
                familyEmail = snapshot.getValue(String::class.java)
                if (familyEmail == null) {
                    Toast.makeText(this, "No email found for family account.", Toast.LENGTH_SHORT).show()
                }
            }

        // Step 2: Fetch linked patient ID
        db.child(currentUserUid).child("linkedPatientId").get()
            .addOnSuccessListener { snapshot ->
                linkedPatientId = snapshot.getValue(String::class.java) ?: ""
                if (linkedPatientId.isEmpty()) {
                    Toast.makeText(this, "No linked patient found.", Toast.LENGTH_LONG).show()
                } else {
                    loadPatientData(linkedPatientId)
                    loadLatestECG(linkedPatientId)
                }
            }
            .addOnFailureListener {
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

                tvPatientName.text = name
                tvPatientCode.text = patientCode

                val status = if (systolic in 90..130 && diastolic in 60..90) "NORMAL" else "IRREGULAR"
                tvHeartStatus.text = "STATUS : $status"

                // ⚠️ Trigger email if irregular
                if (status == "IRREGULAR" && familyEmail != null) {
                    sendAlertEmail(familyEmail!!, name, systolic, diastolic)
                }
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

    private fun sendAlertEmail(familyEmail: String, patientName: String, systolic: Int, diastolic: Int) {
        val subject = "⚠️ Irregular Heart Reading Detected for $patientName"
        val message = """
            Dear Family Member,
            
            An irregular heart reading was detected for your linked patient:
            
            Patient Name: $patientName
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
