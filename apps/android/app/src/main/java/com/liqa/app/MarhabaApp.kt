package com.liqa.app

import android.app.Application

/** Holds the application context the string table needs, and nothing else. */
class MarhabaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Str.install(this)
    }
}
