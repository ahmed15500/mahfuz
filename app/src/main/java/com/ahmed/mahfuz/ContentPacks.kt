package com.ahmed.mahfuz

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

// المحتوى منفصل عن البرنامج: حزم (تفسير/صوت) تنزل جوا التطبيق بلا تحديث APK.
// النص القرآني مرة واحدة مضمن. البيان: content-manifest.json في ريبو جيت هاب.
object ContentPacks {
    private const val MANIFEST =
        "https://raw.githubusercontent.com/ahmed15500/mahfuz/main/content-manifest.json"

    data class Pack(val id: String, val version: Int, val url: String,
                    val sha256: String, val size: Long)

    fun dir(ctx: Context) = File(ctx.filesDir, "content").apply { mkdirs() }
    fun file(ctx: Context, pack: Pack) = File(dir(ctx), "${pack.id}-v${pack.version}.pack")
    fun installed(ctx: Context, id: String): Int =
        dir(ctx).listFiles()?.mapNotNull {
            Regex("$id-v(\\d+)\\.pack").matchEntire(it.name)?.groupValues?.get(1)?.toInt()
        }?.maxOrNull() ?: 0

    fun check(): List<Pack> = try {
        val c = URL(MANIFEST).openConnection() as HttpURLConnection
        c.setRequestProperty("User-Agent", "Mahfuz-Android")
        c.connectTimeout = 8000; c.readTimeout = 8000
        if (c.responseCode != 200) emptyList() else {
            val arr = JSONObject(c.inputStream.bufferedReader().readText())
                .optJSONArray("packs") ?: return emptyList()
            List(arr.length()) { i ->
                val o = arr.getJSONObject(i)
                Pack(o.getString("id"), o.getInt("version"), o.getString("url"),
                    o.optString("sha256"), o.optLong("size"))
            }
        }
    } catch (e: Exception) { emptyList() }

    fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024); var n: Int
            while (input.read(buf).also { n = it } > 0) d.update(buf, 0, n)
        }
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    // ينزل ويتحقق من البصمة قبل الاعتماد، ويمسح الإصدارات القديمة
    fun download(ctx: Context, pack: Pack, onProgress: (Int) -> Unit): Boolean { return try {
        val tmp = File(dir(ctx), "${pack.id}.tmp")
        var url = pack.url; var hops = 0
        while (true) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "Mahfuz-Android")
            c.connectTimeout = 10000; c.readTimeout = 60000
            val code = c.responseCode
            if (code in 300..399 && hops < 5) {
                url = c.getHeaderField("Location") ?: return false; hops++; continue
            }
            if (code != 200) return false
            val total = if (pack.size > 0) pack.size else c.contentLengthLong
            c.inputStream.use { input -> tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024); var done = 0L; var n: Int
                while (input.read(buf).also { n = it } > 0) {
                    out.write(buf, 0, n); done += n
                    if (total > 0) onProgress((done * 100 / total).toInt())
                } } }
            break
        }
        if (pack.sha256.isNotEmpty() && sha256(tmp) != pack.sha256.lowercase()) {
            tmp.delete(); return false
        }
        val dest = file(ctx, pack)
        tmp.renameTo(dest)
        dir(ctx).listFiles()?.filter {
            it.name.startsWith("${pack.id}-v") && it != dest }?.forEach { it.delete() }
        true
    } catch (e: Exception) { false } }
}
