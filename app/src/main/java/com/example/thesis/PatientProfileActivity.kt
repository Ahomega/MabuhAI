package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class PatientProfileActivity : AppCompatActivity() {

    private lateinit var btnLinkFamily: Button
    private lateinit var tvLinkedInfo: TextView
    private lateinit var tvCode: TextView
    private lateinit var btnLogout: Button
    private lateinit var bottomNav: com.google.android.material.bottomnavigation.BottomNavigationView

    private lateinit var auth: FirebaseAuth
    private lateinit var db: DatabaseReference
    private lateinit var currentUid: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        btnLinkFamily = findViewById(R.id.btnLinkFamily)
        tvLinkedInfo = findViewById(R.id.tvLinkedInfo)
        tvCode = findViewById(R.id.tvCode)
        btnLogout = findViewById(R.id.btnLogout)
        bottomNav = findViewById(R.id.bottomNavigationView)

        auth = FirebaseAuth.getInstance()
        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
        db = FirebaseDatabase.getInstance(databaseUrl).reference.child("users")
        currentUid = auth.currentUser?.uid ?: return
        Log.d("AuthCheck", "Current user: ${FirebaseAuth.getInstance().currentUser?.uid}")


        setupBottomNav()
        loadProfileData()

        btnLinkFamily.setOnClickListener {
            startActivity(Intent(this, LinkFamilyActivity::class.java))
        }

        btnLogout.setOnClickListener {
            auth.signOut()
            Toast.makeText(this, "Logged out", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        findViewById<Button>(R.id.btnPastReadings).setOnClickListener {
            startActivity(Intent(this, PastReadingsActivity::class.java))
        }

    }

    private fun setupBottomNav() {
        bottomNav.selectedItemId = R.id.nav_profile
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, PatientHomeActivity::class.java))
                    true
                }
                R.id.nav_chat -> {
                    startActivity(Intent(this, PatientChatActivity::class.java))
                    true
                }
                R.id.nav_profile -> true
                else -> false
            }
        }
    }

    private fun loadProfileData() {
        db.child(currentUid).addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val role = snapshot.child("role").getValue(String::class.java)
                val linkedFamily = snapshot.child("linkedFamilyId").getValue(String::class.java)
                val linkedPatient = snapshot.child("linkedPatientId").getValue(String::class.java)

                when (role) {
                    "Patient" -> {
                        var patientCode = snapshot.child("patientCode").getValue(String::class.java)
                        if (patientCode == null) {
                            patientCode = generatePatientCode()
                            savePatientCode(patientCode)
                        }

                        if (linkedFamily != null && linkedFamily.isNotEmpty()) {
                            tvLinkedInfo.text = "Linked to Family ID: $linkedFamily"
                        } else {
                            tvLinkedInfo.text = "No family linked yet"
                        }
                        tvCode.text = "Patient Code: $patientCode"
                    }

                    "Family" -> {
                        if (linkedPatient != null && linkedPatient.isNotEmpty()) {
                            tvLinkedInfo.text = "Linked to Patient ID: $linkedPatient"
                        } else {
                            tvLinkedInfo.text = "No patient linked yet"
                        }
                        tvCode.visibility = View.GONE
                    }

                    else -> {
                        tvLinkedInfo.text = "Unknown role"
                        tvCode.visibility = View.GONE
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@PatientProfileActivity, "Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun generatePatientCode(): String {
        val random = (10000..99999).random()
        return "#${random.toString(16)}"
    }

    private fun savePatientCode(code: String) {
        val rootRef = FirebaseDatabase.getInstance().reference
        val updates = hashMapOf<String, Any?>(
            "users/$currentUid/patientCode" to code,
            "patient_codes/$code" to currentUid
        )
        rootRef.updateChildren(updates)
    }
}
