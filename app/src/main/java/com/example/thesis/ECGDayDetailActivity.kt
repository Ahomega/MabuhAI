package com.example.thesis

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.components.Description
import android.graphics.Color

class ECGDayDetailActivity : AppCompatActivity() {

    private lateinit var chart: LineChart
    private val readings = mutableListOf<ECGReading>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ecg_day_detail)

        chart = findViewById(R.id.ecgChart)
        loadECGReadings()
    }

    private fun loadECGReadings() {
        val date = intent.getStringExtra("selectedDate") ?: return
        val userId = FirebaseAuth.getInstance().currentUser?.uid ?: return

        val dbRef = FirebaseDatabase.getInstance()
            .reference.child("ecgReadings")
            .child(userId)
            .child(date)
            .child("readings")

        dbRef.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                readings.clear()
                for (child in snapshot.children) {
                    val r = child.getValue(ECGReading::class.java)
                    if (r != null) readings.add(r)
                }
                showGraph(readings)
            }

            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun showGraph(data: List<ECGReading>) {
        val entries = data.mapIndexed { index, r -> Entry(index.toFloat(), r.voltage.toFloat()) }

        val dataSet = LineDataSet(entries, "ECG Voltage (mV)").apply {
            color = Color.RED
            valueTextColor = Color.BLACK
            setDrawCircles(false)
            lineWidth = 2f
            setDrawValues(false)
        }

        val lineData = LineData(dataSet)
        chart.data = lineData
        chart.description = Description().apply { text = "ECG Voltage over Time" }
        chart.invalidate()
    }
}

