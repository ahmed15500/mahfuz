package com.ahmed.mahfuz

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// التفسير الميسر حرفيًا من مصدره (مجمع الملك فهد) عبر AlQuran Cloud عند الطلب،
// ويتخزن محليًا فيشتغل أوفلاين بعدها. لا تضمين في الـAPK ولا إعادة نشر:
// إذن إعادة النشر من المجمع غير مؤكد كتابيًا بعد — انظر NOTICE.
// لو وصل إذن، نفس الملفات تدخل حزمة محتوى من content-manifest.json بلا تغيير كود.
object Tafsir {
    private fun dir(ctx: Context) = File(ctx.filesDir, "tafsir-muyassar").apply { mkdirs() }
    private fun file(ctx: Context, surah: Int, ayah: Int) =
        File(dir(ctx), "%03d%03d.txt".format(surah, ayah))

    fun cached(ctx: Context, surah: Int, from: Int, to: Int): List<Pair<Int, String>>? {
        val out = mutableListOf<Pair<Int, String>>()
        for (a in from..to) {
            val f = file(ctx, surah, a)
            if (!f.exists() || f.length() == 0L) return null
            out.add(a to f.readText())
        }
        return out
    }

    // ينزل الناقص فقط؛ يرجع null لو النت مش متاح ولسه ما اتخزنش
    fun fetch(ctx: Context, surah: Int, from: Int, to: Int): List<Pair<Int, String>>? {
        cached(ctx, surah, from, to)?.let { return it }
        for (a in from..to) {
            val f = file(ctx, surah, a)
            if (f.exists() && f.length() > 0) continue
            try {
                val c = URL("https://api.alquran.cloud/v1/ayah/$surah:$a/ar.muyassar")
                    .openConnection() as HttpURLConnection
                c.setRequestProperty("User-Agent", "Mahfuz-Android")
                c.connectTimeout = 10000; c.readTimeout = 20000
                if (c.responseCode != 200) return null
                val text = JSONObject(c.inputStream.bufferedReader().readText())
                    .getJSONObject("data").getString("text")
                if (text.isBlank()) return null
                f.writeText(text)
            } catch (e: Exception) { return null }
        }
        return cached(ctx, surah, from, to)
    }
}
