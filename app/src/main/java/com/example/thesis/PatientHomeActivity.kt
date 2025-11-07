package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.widget.ImageButton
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
import java.text.SimpleDateFormat
import java.util.*

private lateinit var tvPPG: TextView

class PatientHomeActivity : AppCompatActivity() {

    private lateinit var tvPatientCode: TextView
    private lateinit var tvHeartStatus: TextView
    private lateinit var bottomNav: BottomNavigationView
    private lateinit var ecgChart: LineChart
    private lateinit var db: DatabaseReference
    private lateinit var auth: FirebaseAuth
    private lateinit var currentUid: String
    private var familyEmail: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_patient_home)

        tvPPG = findViewById(R.id.tvPPG)
        tvPatientCode = findViewById(R.id.tvPatientCode)
        tvHeartStatus = findViewById(R.id.tvHeartStatus)
        bottomNav = findViewById(R.id.bottomNavigationView)
        ecgChart = findViewById(R.id.ecgChart)

        auth = FirebaseAuth.getInstance()
        db = FirebaseDatabase.getInstance().reference.child("users")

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
        db.child(currentUid).addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val patientCode = snapshot.child("patientCode").getValue(String::class.java) ?: "N/A"
                val systolic = snapshot.child("ppg/systolic").getValue(Int::class.java) ?: 0
                val diastolic = snapshot.child("ppg/diastolic").getValue(Int::class.java) ?: 0

                tvPatientCode.text = patientCode
                tvPPG.text = "PPG:\n$diastolic/$systolic"

                val status = if (systolic in 90..130 && diastolic in 60..90) "NORMAL" else "IRREGULAR"
                tvHeartStatus.text = "STATUS: $status"

                if (status == "IRREGULAR") {
                    sendAlertEmail(familyEmail, systolic, diastolic)
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@PatientHomeActivity, "Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    // ✅ Load ECG data for the current date only
    private fun loadTodayECG() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val ecgRef = db.child(currentUid).child("ecg_readings").child(today)

        ecgRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val ecgValues = mutableListOf<Entry>()
                val readings = snapshot.children.sortedBy { it.key?.toLongOrNull() ?: 0L }

                readings.forEachIndexed { index, timeSnap ->
                    val voltage = timeSnap.child("voltage").getValue(Double::class.java)
                    if (voltage != null) {
                        ecgValues.add(Entry(index.toFloat(), voltage.toFloat()))
                    }
                }
                updateECGChart(ecgValues)
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@PatientHomeActivity, "Failed to load ECG: ${error.message}", Toast.LENGTH_SHORT).show()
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
