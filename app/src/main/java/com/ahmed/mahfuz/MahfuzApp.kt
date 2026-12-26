package com.ahmed.mahfuz

import android.app.Application
import android.content.Context
import java.io.File

class MahfuzApp : Application() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                @Suppress("DEPRECATION")
                val code = packageManager.getPackageInfo(packageName, 0).versionCode
                File(filesDir, "last-crash.txt")
                    .writeText("versionCode=" + code + "\n" + e.stackTraceToString())
            } catch (_: Exception) {}
            prev?.uncaughtException(t, e)
        }
    }
}
