package com.example.thesis

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class FamilyHomeActivity : AppCompatActivity() {

    private lateinit var ecgChart: LineChart
    private lateinit var tvPPG: TextView
    private lateinit var tvHeartStatus: TextView
    private lateinit var chatBtn: Button

    private lateinit var db: DatabaseReference
    private lateinit var linkedPatientId: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_family_home)

        ecgChart = findViewById(R.id.ecgChart)
        tvPPG = findViewById(R.id.tvPPG)
        tvHeartStatus = findViewById(R.id.tvHeartStatus)
        chatBtn = findViewById(R.id.buttonChat)

        val currentUserUid = FirebaseAuth.getInstance().currentUser!!.uid
        db = FirebaseDatabase.getInstance().reference.child("users")

        // Fetch linked patient ID
        db.child(currentUserUid).child("linkedPatientId").get()
            .addOnSuccessListener { snapshot ->
                linkedPatientId = snapshot.getValue(String::class.java) ?: ""
                if (linkedPatientId.isEmpty()) {
                    Toast.makeText(this, "No linked patient found.", Toast.LENGTH_LONG).show()
                } else {
                    startRealtimeMonitoring(linkedPatientId)
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to fetch linked patient ID.", Toast.LENGTH_SHORT).show()
            }

        chatBtn.setOnClickListener {
            startActivity(Intent(this, ChatActivity::class.java))
        }
    }

    private fun startRealtimeMonitoring(patientId: String) {
        val patientRef = db.child(patientId)

        patientRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                // ECG
                val ecgEntries = mutableListOf<Entry>()
                snapshot.child("ecg").children.forEachIndexed { index, child ->
                    val value = child.getValue(Double::class.java)
                    if (value != null) ecgEntries.add(Entry(index.toFloat(), value.toFloat()))
                }
                updateECGChart(ecgEntries)

                // PPG (blood pressure)
                val systolic = snapshot.child("ppg/systolic").getValue(Int::class.java) ?: 0
                val diastolic = snapshot.child("ppg/diastolic").getValue(Int::class.java) ?: 0
                tvPPG.text = "Blood Pressure: $systolic / $diastolic"

                // Optional heart status indicator
                if (systolic in 90..130 && diastolic in 60..90) {
                    tvHeartStatus.text = "Heart Status: Normal"
                } else {
                    tvHeartStatus.text = "Heart Status: Irregular"
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Firebase", "Failed to read patient data: ${error.message}")
            }
        })
    }

    private fun updateECGChart(data: List<Entry>) {
        val dataSet = LineDataSet(data, "ECG Signal")
        dataSet.color = Color.RED
        dataSet.lineWidth = 2f
        dataSet.setDrawCircles(false)

        val lineData = LineData(dataSet)
        ecgChart.data = lineData
        ecgChart.description.isEnabled = false
        ecgChart.xAxis.position = XAxis.XAxisPosition.BOTTOM
        ecgChart.axisRight.isEnabled = false
        ecgChart.invalidate()
    }
}
