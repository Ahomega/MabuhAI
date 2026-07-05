package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class LinkFamilyActivity : AppCompatActivity() {

    private lateinit var database: DatabaseReference
    private lateinit var auth: FirebaseAuth
    private lateinit var layoutPatientCode: LinearLayout
    private lateinit var layoutEnterCode: LinearLayout
    private lateinit var tvPatientCode: TextView
    private lateinit var etPatientCode: EditText
    private lateinit var btnLink: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_link_family)

        // Initialize Firebase
        auth = FirebaseAuth.getInstance()
        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
        database = FirebaseDatabase.getInstance(databaseUrl).reference

        // Bind views
        layoutPatientCode = findViewById(R.id.layoutPatientCode)
        layoutEnterCode = findViewById(R.id.layoutEnterCode)
        tvPatientCode = findViewById(R.id.tvPatientCode)
        etPatientCode = findViewById(R.id.etPatientCode)
        btnLink = findViewById(R.id.btnLink)

        findViewById<ImageButton>(R.id.btnBack).setOnClickListener {
            finish()
        }

        val currentUid = auth.currentUser?.uid ?: return

        // Determine user role and setup UI
        database.child("users").child(currentUid).get().addOnSuccessListener { snapshot ->
            val role = snapshot.child("role").getValue(String::class.java)

            if (role == "Patient") {
                // Show existing code or generate a new one
                layoutPatientCode.visibility = View.VISIBLE
                val existingCode = snapshot.child("patientCode").getValue(String::class.java)
                val code = existingCode ?: generatePatientCode()

                if (existingCode == null) {
                    // Store the code in both the user's profile and the secure lookup node
                    val updates = hashMapOf<String, Any?>(
                        "users/$currentUid/patientCode" to code,
                        "patient_codes/$code" to currentUid
                    )
                    database.updateChildren(updates)
                }

                tvPatientCode.text = code

            } else if (role == "Family") {
                layoutEnterCode.visibility = View.VISIBLE
                btnLink.setOnClickListener { linkToPatient(currentUid) }
            }
        }
    }

    private fun generatePatientCode(): String {
        val random = (10000..99999).random()
        return random.toString(16).uppercase() // Removed the '#' symbol
    }

    private fun linkToPatient(familyUid: String) {
        val enteredCode = etPatientCode.text.toString().trim()
        if (enteredCode.isEmpty()) {
            Toast.makeText(this, "Please enter a patient code", Toast.LENGTH_SHORT).show()
            return
        }

        // Remove '#' for the lookup path key
        val safeCodeKey = enteredCode.replace("#", "")

        // 1. Fetch the value directly from '/patient_codes/{safeCodeKey}'
        database.child("patient_codes").child(safeCodeKey).get()
            .addOnSuccessListener { snapshot ->
                // 2. If the snapshot exists, retrieve the patient's UID
                if (snapshot.exists()) {
                    val patientUid = snapshot.getValue(String::class.java) ?: return@addOnSuccessListener

                    // 3. Write linking values to both users using an atomic update
                    val updates = hashMapOf<String, Any?>(
                        "users/$patientUid/linkedFamilyId" to familyUid,
                        "users/$familyUid/linkedPatientId" to patientUid
                    )

                    database.updateChildren(updates)
                        .addOnSuccessListener {
                            Toast.makeText(this, "Successfully linked to patient!", Toast.LENGTH_SHORT).show()
                            startActivity(Intent(this, FamilyHomeActivity::class.java)) // Fix: Redirect to FamilyHomeActivity if role is Family
                            finish()
                        }
                        .addOnFailureListener { e ->
                            // If this fails, it's likely because of Firebase Rules (cannot write to another user's node)
                            Log.e("LinkFamily", "Failed to link: ${e.message}")
                            Toast.makeText(this, "Failed to link: ${e.message}. Check your Firebase Rules.", Toast.LENGTH_LONG).show()
                            
                            // Fallback: Try at least to link the patient to the family member's own node
                            database.child("users").child(familyUid).child("linkedPatientId").setValue(patientUid)
                                .addOnSuccessListener {
                                    Toast.makeText(this, "Partial link successful (only on your side).", Toast.LENGTH_SHORT).show()
                                    startActivity(Intent(this, FamilyHomeActivity::class.java))
                                    finish()
                                }
                        }
                } else {
                    Toast.makeText(this, "Invalid patient code", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Failed to fetch patient code: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }
}