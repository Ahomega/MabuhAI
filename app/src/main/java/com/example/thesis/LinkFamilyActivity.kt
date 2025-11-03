package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import android.view.View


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
        database = FirebaseDatabase.getInstance().reference.child("users")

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

        database.child(currentUid).get().addOnSuccessListener { snapshot ->
            val role = snapshot.child("role").getValue(String::class.java)

            if (role == "Patient") {
                // Generate or show existing code
                layoutPatientCode.visibility = View.VISIBLE
                val existingCode = snapshot.child("patientCode").getValue(String::class.java)
                val code = existingCode ?: generatePatientCode()

                if (existingCode == null) {
                    database.child(currentUid).child("patientCode").setValue(code)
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
        val code = "#${random.toString(16)}"
        return code
    }

    private fun linkToPatient(familyUid: String) {
        val enteredCode = etPatientCode.text.toString().trim()
        if (enteredCode.isEmpty()) {
            Toast.makeText(this, "Please enter a patient code", Toast.LENGTH_SHORT).show()
            return
        }

        // Find patient with this code
        database.orderByChild("patientCode").equalTo(enteredCode).get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.exists()) {
                    val patientSnapshot = snapshot.children.first()
                    val patientUid = patientSnapshot.key ?: return@addOnSuccessListener

                    // Link both users
                    database.child(patientUid).child("linkedFamilyId").setValue(familyUid)
                    database.child(familyUid).child("linkedPatientId").setValue(patientUid)

                    Toast.makeText(this, "Successfully linked to patient!", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this, PatientProfileActivity::class.java))
                    finish()
                } else {
                    Toast.makeText(this, "Invalid patient code", Toast.LENGTH_SHORT).show()
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to link: ${it.message}", Toast.LENGTH_SHORT).show()
            }
    }
}
