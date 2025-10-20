package com.example.thesis

import android.app.ProgressDialog
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*

class PatientHomeActivity : AppCompatActivity() {

    private lateinit var currentUserUid: String
    private lateinit var linkedUid: String
    private lateinit var db: DatabaseReference

    private lateinit var tvHeartStatus: TextView
    private lateinit var tvPPG: TextView
    private lateinit var ecgChart: LineChart

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_patient_home)

        currentUserUid = FirebaseAuth.getInstance().currentUser!!.uid
        db = FirebaseDatabase.getInstance().reference.child("users")

        tvHeartStatus = findViewById(R.id.tvHeartStatus)
        tvPPG = findViewById(R.id.tvPPG)
        ecgChart = findViewById(R.id.ecgChart)

        val btnLinkFamily = findViewById<Button>(R.id.buttonLinkFamily)
        val familyEmailInput = findViewById<EditText>(R.id.editTextFamilyEmail)
        val chatBtn = findViewById<Button>(R.id.buttonChat)

        tvHeartStatus.text = "Heart Status: Normal"

        btnLinkFamily.setOnClickListener {
            val familyEmailRaw = familyEmailInput.text.toString().trim()
            val familyEmail = familyEmailRaw.lowercase()
            if (familyEmail.isEmpty()) {
                Toast.makeText(this, "Enter family email", Toast.LENGTH_SHORT).show()
            } else {
                linkFamily(familyEmail)
            }
        }

        chatBtn.setOnClickListener {
            if (linkedUid.isEmpty()) {
                Toast.makeText(this, "Link a family member first", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(Intent(this, ChatActivity::class.java))
            }
        }

        // fetch existing linked family
        db.child(currentUserUid).child("linkedFamilyId").get().addOnSuccessListener {
            linkedUid = it.getValue(String::class.java) ?: ""
        }

        // start listening to ECG and PPG
        startRealtimeMonitoring()
    }

    private fun startRealtimeMonitoring() {
        val userRef = db.child(currentUserUid)

        userRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                // ECG
                val ecgValues = mutableListOf<Entry>()
                snapshot.child("ecg").children.forEachIndexed { index, child ->
                    val value = child.getValue(Double::class.java)
                    if (value != null) ecgValues.add(Entry(index.toFloat(), value.toFloat()))
                }
                updateECGChart(ecgValues)

                // PPG
                val systolic = snapshot.child("ppg/systolic").getValue(Int::class.java) ?: 0
                val diastolic = snapshot.child("ppg/diastolic").getValue(Int::class.java) ?: 0
                tvPPG.text = "PPG: $systolic/$diastolic"

                // Optional: derive heart status
                if (systolic in 90..130 && diastolic in 60..90) {
                    tvHeartStatus.text = "Heart Status: Normal"
                } else {
                    tvHeartStatus.text = "Heart Status: Irregular"
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Log.e("Firebase", "Failed to read ECG/PPG: ${error.message}")
            }
        })
    }

    private fun updateECGChart(data: List<Entry>) {
        val dataSet = LineDataSet(data, "ECG Reading")
        dataSet.lineWidth = 2f
        dataSet.setDrawCircles(false)
        dataSet.color = getColor(android.R.color.holo_red_dark)

        val lineData = LineData(dataSet)
        ecgChart.data = lineData
        ecgChart.description.isEnabled = false
        ecgChart.xAxis.position = XAxis.XAxisPosition.BOTTOM
        ecgChart.axisRight.isEnabled = false
        ecgChart.invalidate()
    }

    private fun linkFamily(familyEmail: String) {
        if (familyEmail.isBlank()) {
            Toast.makeText(this, "Please enter a family email", Toast.LENGTH_SHORT).show()
            return
        }

        val progressDialog = ProgressDialog(this)
        progressDialog.setMessage("Searching for family account...")
        progressDialog.setCancelable(false)
        progressDialog.show()

        val normalizedEmail = familyEmail.trim().lowercase()

        db.orderByChild("email").equalTo(normalizedEmail).get()
            .addOnSuccessListener { snapshot ->
                progressDialog.dismiss()

                if (!snapshot.exists()) {
                    Toast.makeText(this, "No account found for $normalizedEmail", Toast.LENGTH_LONG).show()
                    return@addOnSuccessListener
                }

                val familyUid = snapshot.children.first().key
                val familyData = snapshot.children.first().value
                if (familyUid == null || familyData == null) {
                    Toast.makeText(this, "Invalid family data in database", Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                Log.d("FirebaseLink", "Found family UID: $familyUid")

                val updates = hashMapOf<String, Any>(
                    "/$currentUserUid/linkedFamilyId" to familyUid,
                    "/$familyUid/linkedPatientId" to currentUserUid
                )

                db.updateChildren(updates)
                    .addOnSuccessListener {
                        linkedUid = familyUid
                        Toast.makeText(this, "Family linked successfully!", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Failed to link family: ${e.message}", Toast.LENGTH_LONG).show()
                        Log.e("FirebaseLink", "Error updating links", e)
                    }
            }
            .addOnFailureListener { e ->
                progressDialog.dismiss()
                Toast.makeText(this, "Error fetching family account: ${e.message}", Toast.LENGTH_LONG).show()
                Log.e("FirebaseLink", "Database query failed", e)
            }
    }
}
