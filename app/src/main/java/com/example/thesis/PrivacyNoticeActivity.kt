package com.example.thesis

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class PrivacyNoticeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_privacy_notice)

        val tvNotice = findViewById<TextView>(R.id.tvNotice)
        val btnAgree = findViewById<Button>(R.id.btnAgree)
        val btnDisagree = findViewById<Button>(R.id.btnDisagree)

        // You can replace this with your real text (or load from assets)
        tvNotice.text = """
            Lorem ipsum dolor sit amet, consectetur adipiscing elit. 
            Praesent pellentesque augue lorem, vitae tincidunt tortor placerat a.
            Donec condimentum, nunc at rhoncus lobortis, risus nisl posuere risus.
        """.trimIndent()

        btnAgree.setOnClickListener {
            // Go to signup screen
            val intent = Intent(this, SignupActivity::class.java)
            startActivity(intent)
            finish()
        }

        btnDisagree.setOnClickListener {
            // Return to login
            val intent = Intent(this, LoginActivity::class.java)
            startActivity(intent)
            finish()
        }
    }
}
