package com.example.thesis

import android.app.Application

class ThesisApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val urlManager = UrlManager(this)
        Constants.BASE_URL = urlManager.baseUrl
    }
}
