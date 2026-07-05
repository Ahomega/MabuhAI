package com.example.thesis

import android.graphics.Color
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.Description
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class ECGDayDetailActivity : AppCompatActivity() {

    private lateinit var chart: LineChart
    private lateinit var dbRef: DatabaseReference
    private var patientId: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ecg_day_detail)

        chart = findViewById(R.id.ecgChart)
        val tvResult: TextView = findViewById(R.id.tvResult)
        val tvSummary: TextView = findViewById(R.id.tvSummary)

        dbRef = FirebaseDatabase.getInstance().reference.child("users")
        val date = intent.getStringExtra("selectedDate") ?: return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return

        // 1. Fetch linked patient ID first (to handle both Patient and Family roles)
        dbRef.child(uid).child("linkedPatientId").get().addOnSuccessListener { snapshot ->
            val targetId = snapshot.getValue(String::class.java) ?: uid
            patientId = targetId

            // 2. Fetch the AI summary for the correct patient
            val summaryRef = dbRef.child(targetId).child("ecg_sessions").child(date).child("aiSummary")
            summaryRef.addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    val report = snapshot.child("gemini_report").getValue(String::class.java)
                    val result = snapshot.child("result").getValue(String::class.java)

                    tvResult.text = "AI Result: ${result ?: "N/A"}"
                    tvSummary.text = report ?: "No summary available for this date."
                }
                override fun onCancelled(error: DatabaseError) {}
            })

            // 3. Load the chart readings for the correct patient
            loadECGReadings(date)
        }.addOnFailureListener {
            patientId = uid
            loadECGReadings(date)
        }
    }

    private fun loadECGReadings(date: String) {
        val targetId = patientId ?: return
        // Ensure we are pointing to the new 'ecg_sessions' node
        val readingsRef = dbRef.child(targetId).child("ecg_sessions").child(date).child("values")

        readingsRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val entries = mutableListOf<Entry>()

                if (snapshot.exists() && snapshot.value is List<*>) {
                    val list = snapshot.value as List<*>
                    list.forEachIndexed { index, value ->
                        val voltage = (value as? Number)?.toFloat() ?: 0f
                        entries.add(Entry(index.toFloat(), voltage))
                    }
                }

                if (entries.isEmpty()) {
                    chart.clear()
                    chart.setNoDataText("No ECG data available for this date.")
                } else {
                    val dataSet = LineDataSet(entries, "ECG Voltage (mV)").apply {
                        color = Color.RED
                        valueTextColor = Color.BLACK
                        setDrawCircles(false)
                        lineWidth = 2f
                        setDrawValues(false)
                    }

                    chart.data = LineData(dataSet)
                    chart.description = Description().apply {
                        text = "ECG Voltage over Time ($date)"
                    }
                    chart.invalidate()
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }
}