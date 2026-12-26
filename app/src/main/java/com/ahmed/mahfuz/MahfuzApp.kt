package com.ahmed.mahfuz

import android.app.Application
import android.content.Context
import java.io.File

class MahfuzApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try { File(filesDir, "last-crash.txt").writeText(e.stackTraceToString()) } catch (_: Exception) {}
            prev?.uncaughtException(t, e)
        }
    }
}
