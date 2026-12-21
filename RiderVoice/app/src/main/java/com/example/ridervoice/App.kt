package com.example.ridervoice

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        SpeechEngine.init(this)
    }
}
