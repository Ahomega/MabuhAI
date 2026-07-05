package com.example.thesis

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.*

class NotificationAdapter(private val notifications: List<NotificationItem>) :
    RecyclerView.Adapter<NotificationAdapter.NotifViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotifViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_notification, parent, false)
        return NotifViewHolder(view)
    }

    override fun onBindViewHolder(holder: NotifViewHolder, position: Int) {
        val item = notifications[position]
        holder.title.text = item.title
        holder.message.text = item.message

        val date = item.timestamp?.let {
            if (it.isEmpty()) return@let "Unknown time"
            try {
                val timeMillis = it.toLong()
                SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).format(Date(timeMillis))
            } catch (e: Exception) {
                // If it's not a long, it might be a pre-formatted string or something else
                it
            }
        } ?: "Unknown time"
        holder.timestamp.text = date
    }

    override fun getItemCount() = notifications.size

    class NotifViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val title: TextView = itemView.findViewById(R.id.tvTitle)
        val message: TextView = itemView.findViewById(R.id.tvMessage)
        val timestamp: TextView = itemView.findViewById(R.id.tvTimestamp)
    }
}
