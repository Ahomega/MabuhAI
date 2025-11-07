package com.example.thesis

import android.os.Bundle
import android.widget.ImageButton
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class NotificationsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: NotificationAdapter
    private lateinit var dbRef: DatabaseReference
    private lateinit var auth: FirebaseAuth
    private val notificationList = mutableListOf<NotificationItem>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notifications)

        auth = FirebaseAuth.getInstance()
        dbRef = FirebaseDatabase.getInstance().reference

        recyclerView = findViewById(R.id.recyclerNotifications)
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = NotificationAdapter(notificationList)
        recyclerView.adapter = adapter

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener { finish() }

        resolveUserAndLoadNotifications()
    }

    private fun resolveUserAndLoadNotifications() {
        val uid = auth.currentUser?.uid ?: return
        val userRef = dbRef.child("users").child(uid)

        userRef.child("linkedPatientId").get().addOnSuccessListener { snapshot ->
            val patientId = snapshot.getValue(String::class.java)
            if (patientId != null) {
                // Family user → use linked patient’s notifications
                loadNotifications(patientId)
            } else {
                // Patient user → use own notifications
                loadNotifications(uid)
            }
        }.addOnFailureListener {
            loadNotifications(uid)
        }
    }

    private fun loadNotifications(targetId: String) {
        dbRef.child("notifications").child(targetId)
            .orderByChild("timestamp")
            .addValueEventListener(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    notificationList.clear()
                    for (notifSnap in snapshot.children) {
                        val notif = notifSnap.getValue(NotificationItem::class.java)
                        if (notif != null) notificationList.add(0, notif) // newest first
                    }
                    adapter.notifyDataSetChanged()
                }

                override fun onCancelled(error: DatabaseError) {}
            })
    }
}
