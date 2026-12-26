package com.ahmed.mahfuz

import android.content.Context

// نص تنزيل العثماني 1.1 حرفيًا بلا تغيير — Tanzil Project, CC BY 3.0, tanzil.net
object Quran {
    val SURAHS = arrayOf("الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس","هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه","الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم","لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر","فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق","الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة","الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج","نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس","التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد","الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات","القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر","المسد","الإخلاص","الفلق","الناس")
    private var verses: Map<Int, List<String>>? = null

    fun load(ctx: Context): Map<Int, List<String>> {
        verses?.let { return it }
        val map = mutableMapOf<Int, MutableList<String>>()
        ctx.assets.open("quran-uthmani.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (line in lines) {
                if (line.isEmpty() || line.startsWith("#")) continue
                val p1 = line.indexOf('|'); if (p1 < 0) continue
                val p2 = line.indexOf('|', p1 + 1); if (p2 < 0) continue
                val surah = line.substring(0, p1).toIntOrNull() ?: continue
                map.getOrPut(surah) { mutableListOf() }.add(line.substring(p2 + 1))
            }
        }
        verses = map
        return map
    }

    fun passage(ctx: Context, surah: Int, from: Int, to: Int): String {
        val list = load(ctx)[surah] ?: return ""
        val a = (from - 1).coerceIn(0, list.size - 1)
        val b = (to - 1).coerceIn(a, list.size - 1)
        return (a..b).joinToString(" ") { "${list[it]} ﴿${it + 1}﴾" }
    }
    fun ayahCount(ctx: Context, surah: Int) = load(ctx)[surah]?.size ?: 0

    // آيات المقطع برقم كل آية — النص حرفيًا كما في ملف تنزيل
    fun verses(ctx: Context, surah: Int, from: Int, to: Int): List<Pair<Int, String>> {
        val list = load(ctx)[surah] ?: return emptyList()
        val a = (from - 1).coerceIn(0, list.size - 1)
        val b = (to - 1).coerceIn(a, list.size - 1)
        return (a..b).map { (it + 1) to list[it] }
    }
}
