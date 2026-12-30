package com.mym.control

import android.app.Application

class MyMApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    companion object {
        lateinit var instance: MyMApp
            private set
    }
}
