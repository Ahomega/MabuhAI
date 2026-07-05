package com.example.thesis

import android.content.Context
import android.content.SharedPreferences

class UrlManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("app_prefs", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_BASE_URL = "base_url"
        private const val DEFAULT_URL = "http://192.168.1.25:8080/"
    }

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, DEFAULT_URL) ?: DEFAULT_URL
        set(value) {
            prefs.edit().putString(KEY_BASE_URL, if (value.endsWith("/")) value else "$value/").apply()
        }
}
