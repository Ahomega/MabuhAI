package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class PastReadingsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: DateAdapter
    private lateinit var dbRef: DatabaseReference
    private lateinit var patientId: String
    private val dateList = mutableListOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_past_readings)

        recyclerView = findViewById(R.id.recyclerDates)
        recyclerView.layoutManager = LinearLayoutManager(this)
        adapter = DateAdapter(dateList) { date ->
            val intent = Intent(this, ECGDayDetailActivity::class.java)
            intent.putExtra("selectedDate", date)
            startActivity(intent)
        }
        recyclerView.adapter = adapter

        val uid = FirebaseAuth.getInstance().currentUser!!.uid
        dbRef = FirebaseDatabase.getInstance().reference.child("users")

        // Fetch linked patient (for family)
        dbRef.child(uid).child("linkedPatientId").get()
            .addOnSuccessListener { snap ->
                patientId = snap.getValue(String::class.java) ?: uid
                loadDates()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load patient info", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadDates() {
        // Updated to ecg_sessions
        dbRef.child(patientId).child("ecg_sessions")
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    dateList.clear()
                    for (dateSnap in snapshot.children) {
                        dateList.add(dateSnap.key ?: "")
                    }
                    dateList.sortDescending()
                    adapter.notifyDataSetChanged()
                }

                override fun onCancelled(error: DatabaseError) {}
            })
    }
}
