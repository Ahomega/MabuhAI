package com.example.thesis

import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import com.google.android.material.bottomnavigation.BottomNavigationView
import android.content.Intent
import java.util.*


class PatientChatActivity : AppCompatActivity() {

    private lateinit var chatRecyclerView: RecyclerView
    private lateinit var messageInput: EditText
    private lateinit var sendButton: ImageButton
    private lateinit var presetMessagesLayout: LinearLayout
    private lateinit var chatAdapter: ChatAdapter
    private lateinit var currentUserUid: String
    private var linkedUid: String = ""
    private lateinit var database: DatabaseReference
    private var isPatientMode = false
    private val messageList = mutableListOf<Message>()
    private lateinit var presetScroll: HorizontalScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigationView)
        bottomNav.selectedItemId = R.id.nav_chat

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    startActivity(Intent(this, PatientHomeActivity::class.java))
                    true
                }
                R.id.nav_chat -> true
                R.id.nav_profile -> {
                    startActivity(Intent(this, PatientProfileActivity::class.java))
                    true
                }
                else -> false
            }
        }

        chatRecyclerView = findViewById(R.id.chatRecyclerView)
        messageInput = findViewById(R.id.messageInput)
        sendButton = findViewById(R.id.sendButton)
        presetMessagesLayout = findViewById(R.id.presetMessagesLayout)

        currentUserUid = FirebaseAuth.getInstance().currentUser!!.uid
        chatAdapter = ChatAdapter(messageList, currentUserUid)
        chatRecyclerView.layoutManager = LinearLayoutManager(this)
        chatRecyclerView.adapter = chatAdapter
        presetScroll = findViewById(R.id.presetMessagesScroll)

        fetchUserRoleAndLink()
        setupSendButton()
    }

    private fun fetchUserRoleAndLink() {
        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
        val userRef = FirebaseDatabase.getInstance(databaseUrl).reference.child("users").child(currentUserUid)
        userRef.get().addOnSuccessListener { snapshot ->
            val role = snapshot.child("role").getValue(String::class.java)
            when (role) {
                "Patient" -> {
                    isPatientMode = true
                    linkedUid = snapshot.child("linkedFamilyId").getValue(String::class.java) ?: ""
                    presetScroll.visibility = View.VISIBLE
                    setupPresetMessages()

                }
                "Family" -> {
                    isPatientMode = false
                    linkedUid = snapshot.child("linkedPatientId").getValue(String::class.java) ?: ""
                    presetMessagesLayout.visibility = View.GONE
                }
                else -> {
                    Toast.makeText(this, "Role not assigned", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }
            }

            if (linkedUid.isNotEmpty()) {
                val chatPath = if (currentUserUid < linkedUid)
                    "${currentUserUid}_$linkedUid"
                else
                    "${linkedUid}_$currentUserUid"

                Log.d("ChatActivity", "Chat path: $chatPath")
                val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
                database = FirebaseDatabase.getInstance(databaseUrl).reference.child("chats").child(chatPath)
                listenForMessages()

                // Handle preset message from PresetMessageActivity
                val preset = intent.getStringExtra("presetMessage")
                if (!preset.isNullOrEmpty()) {
                    intent.removeExtra("presetMessage")
                    sendMessage(preset)
                }
            } else {
                Toast.makeText(this, "No linked user yet", Toast.LENGTH_SHORT).show()
            }
        }.addOnFailureListener { e ->
            Toast.makeText(this, "Failed to fetch user data: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /** Create nice preset message buttons for emergency */
    private fun setupPresetMessages() {
        presetMessagesLayout.visibility = View.VISIBLE
        val presets = listOf(
            "I need assistance.",
            "I’m feeling dizzy.",
            "Please call me.",
            "Everything is fine.",
            "Time for medication."
        )

        presetMessagesLayout.removeAllViews()

        presets.forEach { text ->
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                setMargins(12, 0, 12, 0)
            }

            val button = Button(this).apply {
                this.text = text
                setBackgroundResource(android.R.drawable.btn_default)
                setPadding(40, 20, 40, 20)
                setOnClickListener { sendMessage(text) }
            }

            presetMessagesLayout.addView(button, params)
        }
    }

    private fun setupSendButton() {
        sendButton.setOnClickListener {
            val text = messageInput.text.toString().trim()
            if (text.isNotEmpty()) {
                messageInput.text.clear()
                sendMessage(text)
            }
        }
    }

    private fun sendMessage(text: String) {
        if (linkedUid.isEmpty()) {
            Toast.makeText(this, "Cannot send message: no linked user", Toast.LENGTH_SHORT).show()
            return
        }

        val messageId = database.push().key ?: return
        val message = Message(
            text = text,
            senderUid = currentUserUid,
            timestamp = System.currentTimeMillis()
        )

        database.child(messageId)
            .setValue(message)
            .addOnSuccessListener {
                Log.d("ChatActivity", "Message sent: $text")
                if (isPatientMode) {
                    createNotificationForMessage(text)
                }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Failed to send message: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun createNotificationForMessage(text: String) {
        val databaseUrl = "https://mabuhai-2025-default-rtdb.asia-southeast1.firebasedatabase.app"
        val rootRef = FirebaseDatabase.getInstance(databaseUrl).reference
        
        val notificationId = rootRef.child("notifications").child(currentUserUid).push().key ?: return
        
        val timestamp = System.currentTimeMillis().toString()
        
        val notification = NotificationItem(
            title = "Patient Alert",
            message = text,
            timestamp = timestamp,
            details = "Sent from Chat"
        )
        
        rootRef.child("notifications").child(currentUserUid).child(notificationId).setValue(notification)
            .addOnSuccessListener {
                Log.d("ChatActivity", "Notification created for: $text")
            }
    }


    private fun listenForMessages() {
        database.addChildEventListener(object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val message = snapshot.getValue(Message::class.java) ?: return
                chatAdapter.addMessage(message)
                chatRecyclerView.scrollToPosition(messageList.size - 1)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@PatientChatActivity, "Chat listener cancelled: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }
}
