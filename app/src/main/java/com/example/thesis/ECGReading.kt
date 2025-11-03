package com.example.thesis

data class ECGReading(
    val voltage: Double = 0.0,
    val heartRate: Int = 0,
    val timestamp: Long = 0
)
