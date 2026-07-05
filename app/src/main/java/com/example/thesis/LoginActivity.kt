package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase

class LoginActivity : AppCompatActivity() {

    private lateinit var mAuth: FirebaseAuth
    private lateinit var emailInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var loginBtn: Button
    private lateinit var signupBtn: TextView
    private lateinit var characterImage: ImageView
    private lateinit var settingsBtn: ImageView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        mAuth = FirebaseAuth.getInstance()

        emailInput = findViewById(R.id.editTextEmail)
        passwordInput = findViewById(R.id.editTextPassword)
        loginBtn = findViewById(R.id.buttonLogin)
        signupBtn = findViewById(R.id.buttonSignup)
        characterImage = findViewById(R.id.imageCharacter)
        settingsBtn = findViewById(R.id.buttonSettings)

        settingsBtn.setOnClickListener {
            showIpDialog()
        }

        loginBtn.setOnClickListener {
            val email = emailInput.text.toString().trim()
            val password = passwordInput.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                showReaction(R.drawable.vector_sad)
                Toast.makeText(this, "Fill all fields", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            mAuth.signInWithEmailAndPassword(email, password).addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    showReaction(R.drawable.vector_happy)

                    val uid = mAuth.currentUser!!.uid
                    val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
                    val db = FirebaseDatabase.getInstance(databaseUrl).reference.child("users").child(uid)

                    db.get().addOnSuccessListener { snapshot ->
                        val role = snapshot.child("role").getValue(String::class.java)
                        when (role) {
                            "Patient" -> {
                                startActivity(Intent(this, PatientHomeActivity::class.java))
                                finish()
                            }
                            "Family" -> {
                                startActivity(Intent(this, FamilyHomeActivity::class.java))
                                finish()
                            }
                            else -> Toast.makeText(this, "Role not assigned", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    showReaction(R.drawable.vector_sad)
                    Toast.makeText(this, "Login failed: ${task.exception?.message}", Toast.LENGTH_LONG).show()
                }
            }
        }

        signupBtn.setOnClickListener {
            startActivity(Intent(this, PrivacyNoticeActivity::class.java))
        }
    }

    private fun showReaction(drawableId: Int) {
        characterImage.setImageResource(drawableId)
        characterImage.animate().scaleX(1.05f).scaleY(1.05f).setDuration(150)
            .withEndAction {
                characterImage.animate().scaleX(1f).scaleY(1f).setDuration(150)
            }
    }

    private fun showIpDialog() {
        val urlManager = UrlManager(this)
        val input = EditText(this)
        input.setText(urlManager.baseUrl)
        input.hint = "http://192.168.1.XX:8080/"

        AlertDialog.Builder(this)
            .setTitle("Server Configuration")
            .setMessage("Enter the backend server URL:")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val newUrl = input.text.toString().trim()
                if (newUrl.isNotEmpty()) {
                    urlManager.baseUrl = newUrl
                    Constants.BASE_URL = urlManager.baseUrl
                    NetworkModule.refreshService()
                    Toast.makeText(this, "URL updated to: ${Constants.BASE_URL}", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
