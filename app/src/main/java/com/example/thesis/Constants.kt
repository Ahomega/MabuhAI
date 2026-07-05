package com.example.thesis

import java.util.UUID

object Constants {
    const val BASE_URL = "http://192.168.1.25:8080/" // Change to your local IP
    
    val SERVICE_UUID: UUID = UUID.fromString("4d414255-0001-1000-8000-00805f9b34fb")
    val DATA_CHAR_UUID: UUID = UUID.fromString("4d414255-0002-1000-8000-00805f9b34fb")
    val CONTROL_CHAR_UUID: UUID = UUID.fromString("4d414255-0003-1000-8000-00805f9b34fb")
    val BPM_CHAR_UUID: UUID = UUID.fromString("4d414255-0004-1000-8000-00805f9b34fb")
    
    const val SAMPLING_RATE = 360
}
