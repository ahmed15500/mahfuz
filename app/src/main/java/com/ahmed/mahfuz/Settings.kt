package com.ahmed.mahfuz

import android.content.Context

// إعدادات محفوظ — محلية على الجهاز، بلا حساب وبلا خادم.
data class Prefs(
    var textSize: Float = 32f,
    var font: Int = 0,              // 0 عثماني · 1 نسخ · 2 مبسط
    var darkMode: Int = 0,          // 0 حسب الجهاز · 1 فاتح · 2 ليلي
    var reciter: Int = 0,
    var pauseSec: Int = 3,
    var wirdReminder: Boolean = true,
    var wirdHour: Int = 6,
    var wirdMinute: Int = 30,
    var tasmeeReminder: Boolean = false,
    var surah: Int = 11,
    var fromA: Int = 1,
    var toA: Int = 3
)

object SettingsStore {
    val RECITERS = listOf("مشاري راشد العفاسي", "محمود خليل الحصري", "محمد صديق المنشاوي", "عبد الباسط عبد الصمد")
    val FONTS = listOf("عثماني", "نسخ", "مبسط")
    val DARK_LABELS = listOf("حسب الجهاز", "فاتح", "ليلي")

    fun load(ctx: Context): Prefs {
        val p = ctx.getSharedPreferences("mahfuz-settings", Context.MODE_PRIVATE)
        return Prefs(
            textSize = p.getFloat("textSize", 32f),
            font = p.getInt("font", 0),
            darkMode = p.getInt("darkMode", 0),
            reciter = p.getInt("reciter", 0),
            pauseSec = p.getInt("pauseSec", 3),
            wirdReminder = p.getBoolean("wirdReminder", true),
            wirdHour = p.getInt("wirdHour", 6),
            wirdMinute = p.getInt("wirdMinute", 30),
            tasmeeReminder = p.getBoolean("tasmeeReminder", false),
            surah = p.getInt("surah", 11),
            fromA = p.getInt("fromA", 1),
            toA = p.getInt("toA", 3)
        )
    }

    fun save(ctx: Context, s: Prefs) {
        ctx.getSharedPreferences("mahfuz-settings", Context.MODE_PRIVATE).edit()
            .putFloat("textSize", s.textSize)
            .putInt("font", s.font)
            .putInt("darkMode", s.darkMode)
            .putInt("reciter", s.reciter)
            .putInt("pauseSec", s.pauseSec)
            .putBoolean("wirdReminder", s.wirdReminder)
            .putInt("wirdHour", s.wirdHour)
            .putInt("wirdMinute", s.wirdMinute)
            .putBoolean("tasmeeReminder", s.tasmeeReminder)
            .putInt("surah", s.surah)
            .putInt("fromA", s.fromA)
            .putInt("toA", s.toA)
            .apply()
    }
}
