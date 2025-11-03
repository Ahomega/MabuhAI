package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class PatientHomeActivity : AppCompatActivity() {

    private lateinit var currentUserUid: String
    private lateinit var db: DatabaseReference

    private lateinit var tvHeartStatus: TextView
    private lateinit var tvPPG: TextView
    private lateinit var ecgChart: LineChart
    private lateinit var summaryBox: TextView
    private lateinit var connectBtn: Button
    private lateinit var disconnectBtn: Button
    private lateinit var notifBtn: ImageButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_patient_home)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigationView)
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

        currentUserUid = FirebaseAuth.getInstance().currentUser!!.uid
        db = FirebaseDatabase.getInstance().reference.child("users")

        // UI References
        tvHeartStatus = findViewById(R.id.tvHeartStatus)
        tvPPG = findViewById(R.id.tvPPG)
        ecgChart = findViewById(R.id.ecgChart)
        summaryBox = findViewById(R.id.tvSummary)
        connectBtn = findViewById(R.id.btnConnect)
        disconnectBtn = findViewById(R.id.btnDisconnect)
        notifBtn = findViewById(R.id.btnNotifications)

        tvHeartStatus.text = "Heart Status: Normal"

        /*connectBtn.setOnClickListener {
            Toast.makeText(this, "Connecting to device...", Toast.LENGTH_SHORT).show()
            // TODO: Implement actual device connection
        }

        disconnectBtn.setOnClickListener {
            Toast.makeText(this, "Disconnected", Toast.LENGTH_SHORT).show()
            // TODO: Implement disconnection logic
        }*/

        notifBtn.setOnClickListener {
            startActivity(Intent(this, NotificationsActivity::class.java))
        }

        startRealtimeMonitoring()
        loadSummaryFromFirebase()
    }

    private fun loadSummaryFromFirebase() {
        db.child(currentUserUid).child("aiSummary").addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val summary = snapshot.getValue(String::class.java)
                summaryBox.text = summary ?: "No summary yet. Awaiting AI analysis..."
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Firebase", "Failed to read summary: ${error.message}")
            }
        })
    }

    private fun startRealtimeMonitoring() {
        val userRef = db.child(currentUserUid)

        userRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                // ECG
                val ecgValues = mutableListOf<Entry>()
                snapshot.child("ecg").children.forEachIndexed { index, child ->
                    val value = child.getValue(Double::class.java)
                    if (value != null) ecgValues.add(Entry(index.toFloat(), value.toFloat()))
                }
                updateECGChart(ecgValues)

                // PPG
                val systolic = snapshot.child("ppg/systolic").getValue(Int::class.java) ?: 0
                val diastolic = snapshot.child("ppg/diastolic").getValue(Int::class.java) ?: 0
                tvPPG.text = "PPG: $systolic/$diastolic"

                // Heart status
                if (systolic in 90..130 && diastolic in 60..90) {
                    tvHeartStatus.text = "Heart Status: Normal"
                } else {
                    tvHeartStatus.text = "Heart Status: Irregular"
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Firebase", "Failed to read ECG/PPG: ${error.message}")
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
}
