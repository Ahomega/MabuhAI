package com.example.thesis

import android.graphics.Color
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.ui.semantics.text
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

    // Inside ECGDayDetailActivity.kt

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ecg_day_detail)

        chart = findViewById(R.id.ecgChart)
        // Add these lines to link the summary views
        val tvResult: TextView = findViewById(R.id.tvResult)
        val tvSummary: TextView = findViewById(R.id.tvSummary)

        val date = intent.getStringExtra("selectedDate") ?: return
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return

        // Fetch the summary for this specific date
        val summaryRef = FirebaseDatabase.getInstance().reference
            .child("users").child(uid).child("ecg_sessions").child(date).child("aiSummary")

        summaryRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val report = snapshot.child("gemini_report").getValue(String::class.java)
                val result = snapshot.child("result").getValue(String::class.java)

                tvResult.text = "AI Result: ${result ?: "N/A"}"
                tvSummary.text = report ?: "No summary available for this date."
            }
            override fun onCancelled(error: DatabaseError) {}
        })

        loadECGReadings(date) // Your existing graph loading function
    }

    private fun loadECGReadings(date: String) {
        val targetId = patientId ?: return
        // Updated to ecg_sessions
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
