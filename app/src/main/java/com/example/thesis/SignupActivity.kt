package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class SignupActivity : AppCompatActivity() {

    private lateinit var mAuth: FirebaseAuth
    private lateinit var emailInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var buttonUser: Button
    private lateinit var buttonFamily: Button
    private lateinit var signupBtn: Button
    private lateinit var loginRedirect: TextView

    private var selectedRole: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_sign_up)

        mAuth = FirebaseAuth.getInstance()
        emailInput = findViewById(R.id.editTextEmail)
        passwordInput = findViewById(R.id.editTextPassword)
        buttonUser = findViewById(R.id.buttonPatient)
        buttonFamily = findViewById(R.id.buttonFamily)
        signupBtn = findViewById(R.id.buttonSignup)
        loginRedirect = findViewById(R.id.textViewLoginRedirect)

        // --- Role selection ---
        buttonUser.setOnClickListener {
            selectedRole = "Patient"
            highlightRole(buttonUser, buttonFamily)
        }

        buttonFamily.setOnClickListener {
            selectedRole = "Family"
            highlightRole(buttonFamily, buttonUser)
        }

        // --- Sign up logic ---
        signupBtn.setOnClickListener {
            val emailRaw = emailInput.text.toString().trim()
            val email = emailRaw.lowercase() // normalize email
            val password = passwordInput.text.toString().trim()

            if (email.isEmpty() || password.isEmpty() || selectedRole == null) {
                Toast.makeText(this, "Please fill all fields and select a role", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            mAuth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    if (task.isSuccessful) {
                        val uid = mAuth.currentUser!!.uid
                        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
                        val db = FirebaseDatabase.getInstance(databaseUrl).reference.child("users").child(uid)

                        val userData = mapOf(
                            "email" to email,
                            "role" to selectedRole
                        )

                        db.setValue(userData).addOnSuccessListener {
                            Toast.makeText(this, "Account created successfully!", Toast.LENGTH_SHORT).show()

                            // Navigate based on role
                            when (selectedRole) {
                                "Patient" -> startActivity(Intent(this, PatientHomeActivity::class.java))
                                "Family" -> startActivity(Intent(this, FamilyHomeActivity::class.java))
                            }
                            finish()
                        }.addOnFailureListener {
                            Toast.makeText(this, "Failed to save user data.", Toast.LENGTH_SHORT).show()
                        }

                    } else {
                        Toast.makeText(this, "Signup failed: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                    }
                }
        }

        // --- Redirect to login ---
        loginRedirect.setOnClickListener {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    // --- Helper: Highlight selected role ---
    private fun highlightRole(selected: Button, other: Button) {
        selected.setBackgroundResource(R.drawable.rounded_button_red)
        selected.setTextColor(ContextCompat.getColor(this, android.R.color.white))
        other.setBackgroundResource(R.drawable.rounded_button_outline)
        other.setTextColor(ContextCompat.getColor(this, R.color.maroon))
    }
}
