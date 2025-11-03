package com.example.thesis

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

class ECGReadingAdapter(private val readings: List<ECGReading>) :
    RecyclerView.Adapter<ECGReadingAdapter.ViewHolder>() {

    inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTime: TextView = view.findViewById(R.id.tvTime)
        val tvVoltage: TextView = view.findViewById(R.id.tvVoltage)
        val tvHR: TextView = view.findViewById(R.id.tvHR)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_ecg_reading, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val r = readings[position]
        val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
        holder.tvTime.text = sdf.format(Date(r.timestamp))
        holder.tvVoltage.text = "Voltage: ${r.voltage}V"
        holder.tvHR.text = "Heart Rate: ${r.heartRate} bpm"
    }

    override fun getItemCount() = readings.size
}
